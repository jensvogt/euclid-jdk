package de.jensvogt.euclid.dto.ens;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Request to subscribe a target to a topic.
 *
 * @param sourceErn ERN of the topic messages are published to
 * @param type      delivery protocol: "SQS", "ESM" or "EMAIL"
 * @param targetErn the delivery target: for type "SQS", an EQS queue ERN; for type "ESM", an ESM
 *                  bucket ERN; for type "EMAIL", an email address
 * @param filter    message attribute name to the regular expression its whole value has to match
 *                  for a message to be delivered. Empty, a new subscription gets everything and an
 *                  existing one keeps the filter it has
 */
public record SubscribeRequest(String sourceErn, String type, String targetErn, Map<String, String> filter) {

    /**
     * Creates a new instance of the Builder for constructing a SubscribeRequest object.
     *
     * @return a new Builder instance for constructing SubscribeRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link SubscribeRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The ERN of the topic messages are published to.
         */
        private String sourceErn;

        /**
         * The delivery protocol.
         */
        private String type = "SQS";

        /**
         * The delivery target.
         */
        private String targetErn;

        /**
         * Message attribute name to the regular expression its whole value has to match.
         */
        private Map<String, String> filter = new LinkedHashMap<>();

        /**
         * Sets the ERN of the topic messages are published to.
         *
         * @param sourceErn the topic ERN
         * @return the builder instance
         */
        public Builder sourceErn(String sourceErn) {
            this.sourceErn = sourceErn;
            return this;
        }

        /**
         * Sets the delivery protocol.
         *
         * @param type the delivery protocol: "SQS", "ESM" or "EMAIL"
         * @return the builder instance
         */
        public Builder type(String type) {
            this.type = type;
            return this;
        }

        /**
         * Sets the delivery target.
         *
         * @param targetErn the target: an EQS queue ERN for "SQS", an ESM bucket ERN for "ESM", an
         *                  email address for "EMAIL"
         * @return the builder instance
         */
        public Builder targetErn(String targetErn) {
            this.targetErn = targetErn;
            return this;
        }

        /**
         * Sets the filter: message attribute name to the regular expression its whole value has to
         * match for a message to be delivered.
         *
         * @param filter the filter; {@code null} or empty delivers everything to a new subscription and
         *               leaves an existing one's filter as it is
         * @return the builder instance
         */
        public Builder filter(Map<String, String> filter) {
            this.filter = filter == null ? new LinkedHashMap<>() : new LinkedHashMap<>(filter);
            return this;
        }

        /**
         * Builds and returns a new instance of SubscribeRequest using the properties set on the Builder.
         *
         * @return a new SubscribeRequest instance.
         */
        public SubscribeRequest build() {
            return new SubscribeRequest(sourceErn, type, targetErn, filter);
        }
    }
}
