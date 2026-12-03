package com.pulsemonitor.common.net;

import com.pulsemonitor.common.protocol.Message;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.locks.ReentrantLock;

/** Writes messages to a socket: 4 bytes length, then the JSON text. Safe to use from many threads. */
public final class MessageWriter {

    private final DataOutputStream out;

    // Concurrency: write lock - without it, two threads could mix the bytes of their messages.
    // ReentrantLock instead of synchronized: in Java 21, a virtual thread that blocks inside synchronized
    // also blocks the real thread that carries it.
    private final ReentrantLock writeLock = new ReentrantLock();

    public MessageWriter(OutputStream out) {
        this.out = new DataOutputStream(new BufferedOutputStream(out, 64 * 1024));
    }

    public void write(Message message) throws IOException {
        // Slow part first, outside the lock, so other threads wait as little as possible.
        byte[] json = JsonCodec.encode(message);
        if (json.length > MessageReader.MAX_MESSAGE_BYTES) {
            throw new ProtocolException("Message too long: " + json.length + " bytes");
        }
        writeLock.lock();
        try {
            out.writeInt(json.length);
            out.write(json);
            out.flush();
        } finally {
            writeLock.unlock();
        }
    }
}
