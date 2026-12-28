package de.jensvogt.euclid.dto.eap.model;

import java.util.List;

/**
 * The gateway's acknowledgement of a log subscription: which instances it covers and where each
 * runs.
 *
 * @param subscription  the subscription's ID, which every {@link LogBatch} of it carries
 * @param applicationId the application subscribed to
 * @param targets       the instances covered. Empty for an application with no instances, which
 *                      is an answer rather than an error. The instances are resolved once, when the
 *                      subscription is made, so one started later is not added to it
 */
public record LogsAck(String subscription, String applicationId, List<LogTarget> targets) {
}
