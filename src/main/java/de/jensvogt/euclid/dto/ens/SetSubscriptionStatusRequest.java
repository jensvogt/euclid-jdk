package de.jensvogt.euclid.dto.ens;

/**
 * Request to switch a subscription's delivery on or off without deleting it.
 *
 * @param ern    ERN of the subscription to switch on or off
 * @param status "ACTIVE" or "INACTIVE", any case
 */
public record SetSubscriptionStatusRequest(String ern, String status) {

    /**
     * Creates a new instance of the Builder for constructing a SetSubscriptionStatusRequest object.
     *
     * @return a new Builder instance for constructing SetSubscriptionStatusRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link SetSubscriptionStatusRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The ERN of the subscription to switch on or off.
         */
        private String ern;

        /**
         * The subscription's new status.
         */
        private String status;

        /**
         * Sets the ERN of the subscription to switch on or off.
         *
         * @param ern the subscription ERN
         * @return the builder instance
         */
        public Builder ern(String ern) {
            this.ern = ern;
            return this;
        }

        /**
         * Sets the subscription's new status.
         *
         * @param status "ACTIVE" to deliver, "INACTIVE" to stop delivering; any case
         * @return the builder instance
         */
        public Builder status(String status) {
            this.status = status;
            return this;
        }

        /**
         * Builds and returns a new instance of SetSubscriptionStatusRequest using the properties set on the Builder.
         *
         * @return a new SetSubscriptionStatusRequest instance.
         */
        public SetSubscriptionStatusRequest build() {
            return new SetSubscriptionStatusRequest(ern, status);
        }
    }
}
