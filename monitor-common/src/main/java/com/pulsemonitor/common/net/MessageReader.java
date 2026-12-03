package com.pulsemonitor.common.net;

import com.pulsemonitor.common.protocol.Message;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

/**
 * Reads messages from a socket.
 *
 * <p>TCP delivers a stream of bytes without borders. So each message starts with 4 bytes that hold the length of
 * the JSON text that follows. Only one thread may read from a connection.
 */
public final class MessageReader {

    /** A longer message is refused, so a wrong length can never fill the memory. */
    public static final int MAX_MESSAGE_BYTES = 8 * 1024 * 1024;

    private final DataInputStream in;

    public MessageReader(InputStream in) {
        this.in = new DataInputStream(new BufferedInputStream(in, 64 * 1024));
    }

    /** Waits for the next message. Throws {@link EOFException} when the other side closed the connection. */
    public Message read() throws IOException {
        int length = in.readInt();
        if (length <= 0 || length > MAX_MESSAGE_BYTES) {
            throw new ProtocolException("Invalid message length: " + length);
        }
        byte[] json = in.readNBytes(length);
        if (json.length < length) {
            throw new EOFException("Connection closed in the middle of a message");
        }
        return JsonCodec.decode(json);
    }
}
