package de.jensvogt.euclid.dto.ens;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Response returned after successfully creating a subscription.
 *
 * @param ern       ERN of the newly created subscription
 * @param sourceErn ERN of the topic messages are published to
 * @param type      delivery protocol
 * @param targetErn the delivery target: an EQS queue ERN, an ESM bucket ERN or an email address
 * @param status    "ACTIVE" for a new subscription. Subscribing again leaves the status as it was, so
 *                  "INACTIVE" says that nothing is delivered until it is activated
 * @param filter    message attribute name to the regular expression its whole value has to match;
 *                  empty delivers everything
 */
public record SubscribeResponse(String ern, String sourceErn, String type, String targetErn, String status,
                                Map<String, String> filter) {

    /**
     * Creates a new instance of the Builder for constructing a SubscribeResponse object.
     *
     * @return a new Builder instance for constructing SubscribeResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link SubscribeResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The ERN of the newly created subscription.
         */
        private String ern;

        /**
         * The ERN of the topic messages are published to.
         */
        private String sourceErn;

        /**
         * The delivery protocol.
         */
        private String type;

        /**
         * The delivery target.
         */
        private String targetErn;

        /**
         * The subscription's status.
         */
        private String status;

        /**
         * The subscription's filter.
         */
        private Map<String, String> filter = new LinkedHashMap<>();

        /**
         * Sets the ERN of the newly created subscription.
         *
         * @param ern the subscription ERN
         * @return the builder instance
         */
        public Builder ern(String ern) {
            this.ern = ern;
            return this;
        }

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
         * @param type the delivery protocol
         * @return the builder instance
         */
        public Builder type(String type) {
            this.type = type;
            return this;
        }

        /**
         * Sets the ERN of the delivery target.
         *
         * @param targetErn the target ERN
         * @return the builder instance
         */
        public Builder targetErn(String targetErn) {
            this.targetErn = targetErn;
            return this;
        }

        /**
         * Sets the subscription's status.
         *
         * @param status "ACTIVE" or "INACTIVE"
         * @return the builder instance
         */
        public Builder status(String status) {
            this.status = status;
            return this;
        }

        /**
         * Sets the subscription's filter.
         *
         * @param filter message attribute name to regular expression; empty delivers everything
         * @return the builder instance
         */
        public Builder filter(Map<String, String> filter) {
            this.filter = filter == null ? new LinkedHashMap<>() : new LinkedHashMap<>(filter);
            return this;
        }

        /**
         * Builds and returns a new instance of SubscribeResponse using the properties set on the Builder.
         *
         * @return a new SubscribeResponse instance.
         */
        public SubscribeResponse build() {
            return new SubscribeResponse(ern, sourceErn, type, targetErn, status, filter);
        }
    }
}
