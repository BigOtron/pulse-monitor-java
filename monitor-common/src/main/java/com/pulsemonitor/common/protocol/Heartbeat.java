package com.pulsemonitor.common.protocol;

/** "I am still here." Sent every 5 seconds in both directions. */
public record Heartbeat() implements Message {
}
