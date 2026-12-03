package com.pulsemonitor.agent.command;

import com.pulsemonitor.common.protocol.Message;

/** One thing the server asked this agent to do. */
// Pattern: Command - a request becomes an object, so it can wait in a queue and run on another thread.
public interface AgentCommand {

    /** Does the work and returns the answer for the server. */
    Message execute() throws Exception;
}
