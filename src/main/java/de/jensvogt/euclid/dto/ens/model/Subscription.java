package de.jensvogt.euclid.dto.ens.model;

import java.util.Map;

/**
 * Mirrors {@code Euclid::Dto::ENS::Subscription} from the Euclid server: a target subscribed to
 * receive messages published to a topic.
 *
 * @param ern       the subscription's ERN
 * @param sourceErn ERN of the topic messages are published to
 * @param type      delivery protocol: "SQS", "ESM" or "EMAIL"
 * @param targetErn the delivery target: for type "SQS", an EQS queue ERN; for type "ESM", an ESM
 *                  bucket ERN; for type "EMAIL", an email address
 * @param status    "ACTIVE", or "INACTIVE" while nothing is delivered to the target
 * @param filter    message attribute name to the regular expression its whole value has to match;
 *                  empty delivers everything
 * @param created   creation timestamp
 * @param modified  last-modified timestamp
 */
public record Subscription(String ern, String sourceErn, String type, String targetErn, String status,
                           Map<String, String> filter, String created, String modified) {
}
