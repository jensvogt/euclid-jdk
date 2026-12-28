package de.jensvogt.euclid.dto.ens.model;

/**
 * An email an EMAIL subscription has not sent yet, or gave up on, as list-emails describes it. A sent
 * email is deleted, so it never appears here.
 *
 * @param emailId         the email's id
 * @param messageId       id of the topic message the email carries
 * @param subscriptionErn ERN of the EMAIL subscription it is sent for
 * @param recipient       the address it is sent to
 * @param subject         its subject: the message's {@code subject} attribute, or the topic's name
 * @param status          "PENDING" while waiting for its next attempt, "SENDING" while being sent,
 *                        "FAILED" once refused for good or out of attempts
 * @param attempts        how many times sending it was tried
 * @param lastError       why the last attempt failed; empty if none did
 * @param created         creation timestamp
 * @param nextAttemptAt   when it is tried next; only set for a PENDING email
 * @param expireAt        when it is deleted; set for a FAILED email
 */
public record Email(String emailId, String messageId, String subscriptionErn, String recipient, String subject,
                    String status, long attempts, String lastError, String created, String nextAttemptAt,
                    String expireAt) {
}
