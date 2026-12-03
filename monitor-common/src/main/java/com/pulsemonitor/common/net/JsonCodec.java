package com.pulsemonitor.common.net;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pulsemonitor.common.protocol.Message;
import java.io.IOException;

/** Turns messages into JSON bytes and back. Safe to use from many threads. */
public final class JsonCodec {

    // ObjectMapper is thread-safe once it is configured, so one shared instance is enough.
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private JsonCodec() {
    }

    public static byte[] encode(Message message) throws ProtocolException {
        try {
            return MAPPER.writerFor(Message.class).writeValueAsBytes(message);
        } catch (JsonProcessingException e) {
            throw new ProtocolException("Cannot turn message into JSON: " + message.getClass().getSimpleName(), e);
        }
    }

    public static Message decode(byte[] json) throws ProtocolException {
        try {
            Message message = MAPPER.readValue(json, Message.class);
            if (message == null) {
                throw new ProtocolException("Message is null");
            }
            return message;
        } catch (ProtocolException e) {
            throw e;
        } catch (IOException e) {
            throw new ProtocolException("Not a valid message", e);
        }
    }
}
