package com.pulsemonitor.server.net;

import com.pulsemonitor.common.net.MessageReader;
import com.pulsemonitor.common.net.MessageWriter;
import com.pulsemonitor.common.protocol.Message;
import com.pulsemonitor.common.util.DropOldestQueue;
import java.io.IOException;
import java.net.Socket;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One TCP connection to an agent or a client. There are two ways to send:
 * <ul>
 *   <li>{@link #sendNow} writes immediately. Used for answers and commands, which must never get lost.</li>
 *   <li>{@link #sendLater} puts the message into a queue and returns at once. Used for live data. If the other side
 *       is too slow, the oldest messages are dropped, so one slow client never slows down an agent.</li>
 * </ul>
 */
public final class Connection implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(Connection.class);
    private static final int OUTGOING_CAPACITY = 100;

    private final Socket socket;
    private final MessageReader reader;
    private final MessageWriter writer;
    private final DropOldestQueue<Message> outgoing = new DropOldestQueue<>(OUTGOING_CAPACITY);
    private volatile Thread writerThread;
    private volatile long lastReceivedNanos = System.nanoTime();

    public Connection(Socket socket) throws IOException {
        this.socket = socket;
        this.reader = new MessageReader(socket.getInputStream());
        this.writer = new MessageWriter(socket.getOutputStream());
    }

    /** Starts the thread that empties the outgoing queue. */
    // Concurrency: one virtual writer thread per connection.
    void startWriter() {
        writerThread = Thread.ofVirtual().name("writer-" + remoteAddress()).start(() -> {
            try {
                while (true) {
                    writer.write(outgoing.take());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // the connection is closing
            } catch (IOException e) {
                close(); // wakes up the reading thread, which cleans up
            }
        });
    }

    public Message read() throws IOException {
        Message message = reader.read();
        lastReceivedNanos = System.nanoTime();
        return message;
    }

    public void sendNow(Message message) throws IOException {
        writer.write(message);
    }

    public void sendLater(Message message) {
        outgoing.add(message);
    }

    /** How long the other side has been silent. Uses nanoTime, which does not jump when the clock is changed. */
    public Duration silentFor() {
        return Duration.ofNanos(System.nanoTime() - lastReceivedNanos);
    }

    /** Limits how long {@link #read} waits. Zero means no limit. */
    void setReadTimeout(Duration timeout) throws IOException {
        socket.setSoTimeout((int) timeout.toMillis());
    }

    public String remoteAddress() {
        return String.valueOf(socket.getRemoteSocketAddress());
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException e) {
            log.debug("Closing failed", e);
        }
        Thread thread = writerThread;
        if (thread != null) {
            thread.interrupt();
        }
    }
}
