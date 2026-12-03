package com.pulsemonitor.common.protocol;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * Anything that travels over the network.
 *
 * <p>The interface is sealed: the compiler knows every message type, so a {@code switch} over messages can be
 * checked for completeness. In JSON, the field {@code type} says which record to create.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = AgentHello.class, name = "AgentHello"),
        @JsonSubTypes.Type(value = ClientHello.class, name = "ClientHello"),
        @JsonSubTypes.Type(value = HelloAck.class, name = "HelloAck"),
        @JsonSubTypes.Type(value = Heartbeat.class, name = "Heartbeat"),
        @JsonSubTypes.Type(value = ErrorMessage.class, name = "ErrorMessage"),
        @JsonSubTypes.Type(value = MetricsSnapshot.class, name = "MetricsSnapshot"),
        @JsonSubTypes.Type(value = Subscribe.class, name = "Subscribe"),
        @JsonSubTypes.Type(value = Unsubscribe.class, name = "Unsubscribe"),
        @JsonSubTypes.Type(value = MachineListUpdate.class, name = "MachineListUpdate"),
        @JsonSubTypes.Type(value = KillProcessRequest.class, name = "KillProcessRequest"),
        @JsonSubTypes.Type(value = RefreshRequest.class, name = "RefreshRequest"),
        @JsonSubTypes.Type(value = CommandResult.class, name = "CommandResult"),
        @JsonSubTypes.Type(value = ProcessDetailsRequest.class, name = "ProcessDetailsRequest"),
        @JsonSubTypes.Type(value = ProcessDetailsResponse.class, name = "ProcessDetailsResponse"),
        @JsonSubTypes.Type(value = HistoryRequest.class, name = "HistoryRequest"),
        @JsonSubTypes.Type(value = HistoryResponse.class, name = "HistoryResponse"),
        @JsonSubTypes.Type(value = TopProcessesRequest.class, name = "TopProcessesRequest"),
        @JsonSubTypes.Type(value = TopProcessesResponse.class, name = "TopProcessesResponse"),
        @JsonSubTypes.Type(value = AlertListRequest.class, name = "AlertListRequest"),
        @JsonSubTypes.Type(value = AlertListResponse.class, name = "AlertListResponse"),
        @JsonSubTypes.Type(value = AlertRaised.class, name = "AlertRaised"),
        @JsonSubTypes.Type(value = AlertResolved.class, name = "AlertResolved")
})
public sealed interface Message permits
        Request, Reply,
        AgentHello, ClientHello, HelloAck, Heartbeat, ErrorMessage, MetricsSnapshot,
        Subscribe, Unsubscribe, MachineListUpdate, AlertRaised, AlertResolved {
}
