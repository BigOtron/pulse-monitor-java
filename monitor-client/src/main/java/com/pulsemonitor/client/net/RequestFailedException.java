package com.pulsemonitor.client.net;

/** The server answered a request with an error. The message can be shown to the user. */
public final class RequestFailedException extends RuntimeException {

    public RequestFailedException(String message) {
        super(message);
    }
}
