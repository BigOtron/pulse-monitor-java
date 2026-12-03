package com.pulsemonitor.client.net;

import com.pulsemonitor.common.net.MessageReader;
import com.pulsemonitor.common.net.MessageWriter;
import com.pulsemonitor.common.net.ProtocolDefaults;
import com.pulsemonitor.common.protocol.ClientHello;
import com.pulsemonitor.common.protocol.HelloAck;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.protocol.Request;
import com.pulsemonitor.common.util.Shutdown;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Talks to the server. Every method may be called from the user interface thread, because none of them waits for the
 * network: sending happens on its own thread, and answers arrive through futures.
 */
public final class ServerConnection implements AutoCloseable {

    private final String host;
    private final int port;
    private final ClientHello hello;
    // A little longer than the server's limit, so the server's clearer error message wins.
    private final RequestTracker requests =
            new RequestTracker(ProtocolDefaults.REQUEST_TIMEOUT.plus(Duration.ofSeconds(2)));

    // Concurrency: one sender thread keeps the messages in order and keeps the user interface free.
    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(200), Thread.ofPlatform().daemon().name("client-sender").factory());

    private volatile Socket socket;
    private volatile MessageWriter writer;
    private volatile Duration clockOffset = Duration.ZERO;

    public ServerConnection(String host, int port, ClientHello hello) {
        this.host = host;
        this.port = port;
        this.hello = hello;
    }

    public String address() {
        return host + ":" + port;
    }

    /** Connects and signs in. Returns the server's answer: {@link HelloAck} or an error. Blocks. */
    Message open(MessageReader[] readerOut) throws IOException {
        Socket s = new Socket();
        socket = s; // set first, so close() can interrupt a slow connect
        s.setTcpNoDelay(true);
        s.connect(new InetSocketAddress(host, port), (int) ProtocolDefaults.CONNECT_TIMEOUT.toMillis());
        // The server sends heartbeats. If nothing at all arrives, read() fails and we reconnect.
        s.setSoTimeout((int) ProtocolDefaults.SILENCE_TIMEOUT.toMillis());
        MessageWriter w = new MessageWriter(s.getOutputStream());
        MessageReader r = new MessageReader(s.getInputStream());
        w.write(hello);
        Message answer = r.read();
        if (answer instanceof HelloAck ack) {
            clockOffset = Duration.between(Instant.now(), ack.serverTime());
            writer = w;
        }
        readerOut[0] = r;
        return answer;
    }

    /** Ends the current connection. Waiting requests fail. */
    void disconnect() {
        writer = null;
        Socket s = socket;
        if (s != null) {
            try {
                s.close();
            } catch (IOException e) {
                // It is closed either way.
            }
        }
        requests.failAll("The connection to the server was lost.");
    }

    boolean completeRequest(Message message) {
        return requests.complete(message);
    }

    /** Sends in the background. Does nothing while there is no connection. */
    public void send(Message message) {
        try {
            sender.execute(() -> write(message));
        } catch (RejectedExecutionException e) {
            disconnect(); // 200 messages are waiting: the connection is stuck
        }
    }

    /** Sends a request. The future ends on another thread, so use Platform.runLater to show the result. */
    public CompletableFuture<Message> request(Request request) {
        if (writer == null) {
            return CompletableFuture.failedFuture(new RequestFailedException("Not connected to the server."));
        }
        CompletableFuture<Message> answer = requests.register(request.requestId());
        send(request);
        return answer;
    }

    private void write(Message message) {
        MessageWriter w = writer;
        if (w == null) {
            return;
        }
        try {
            w.write(message);
        } catch (IOException e) {
            disconnect(); // wakes up the reading thread, which reconnects
        }
    }

    /** The time on the server. History requests use it, because the server stamps all samples with its own clock. */
    public Instant serverNow() {
        return Instant.now().plus(clockOffset);
    }

    @Override
    public void close() {
        disconnect();
        Shutdown.stop("sender", sender);
    }
}
