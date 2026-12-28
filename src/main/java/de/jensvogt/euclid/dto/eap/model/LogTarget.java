package de.jensvogt.euclid.dto.eap.model;

/**
 * One instance a log subscription covers, as the gateway's acknowledgement lists it.
 *
 * @param instanceId the instance's ID
 * @param node       the worker node it runs on; empty for an instance the manager runs itself
 * @param host       the host it runs on, for display only
 * @param available  whether its output can be streamed right now: always for the manager's own
 *                   instances, and for a node's only while that node's worker is connected to the
 *                   gateway. An unavailable instance sends no backlog, so a client waiting for
 *                   every backlog to end must not wait for this one
 */
public record LogTarget(String instanceId, String node, String host, boolean available) {
}
