package com.pulsemonitor.client.net;

/** How the client is connected right now. */
public enum ConnectionState {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    /** The server refused the token. Trying again makes no sense. */
    REFUSED
}
