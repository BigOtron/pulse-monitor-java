package com.pulsemonitor.common.protocol;

/** Reason of an {@link ErrorMessage}. */
public enum ErrorCode {
    /** The token is wrong, or the first message was not a hello. */
    UNAUTHORIZED,
    /** Another agent signed in with the same name. */
    REPLACED,
    /** The message cannot be handled. */
    BAD_REQUEST,
    /** The machine has no connected agent. */
    MACHINE_OFFLINE,
    /** The process does not exist any more. */
    NOT_FOUND,
    /** The agent did not answer in time. */
    TIMEOUT,
    /** The database cannot be reached. */
    DATABASE_UNAVAILABLE,
    /** Anything unexpected. */
    INTERNAL
}
