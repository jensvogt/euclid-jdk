package de.jensvogt.euclid.dto.eap.model;

import java.util.List;

/**
 * One {@code "log"} frame: a batch of lines from one instance of one subscription.
 *
 * <p>A backlog may take several batches, the last of which says {@link #backlogEnd()} - sent even
 * when the backlog was empty, so that a client printing "the last N lines and exit" knows when it
 * has them. Everything after that is live output, with {@link #backlog()} false.
 *
 * @param subscription  the subscription the batch belongs to, as the acknowledgement named it
 * @param applicationId the application the lines came from
 * @param instanceId    the instance the lines came from
 * @param node          the worker node the instance runs on; empty for the manager's own
 * @param host          the host the instance runs on
 * @param backlog       whether these lines were written before the subscription was made
 * @param backlogEnd    whether this is the last batch of the instance's backlog; always false on a
 *                      live batch
 * @param entries       the lines, oldest first
 */
public record LogBatch(String subscription, String applicationId, String instanceId, String node, String host,
                       boolean backlog, boolean backlogEnd, List<LogEntry> entries) {
}
