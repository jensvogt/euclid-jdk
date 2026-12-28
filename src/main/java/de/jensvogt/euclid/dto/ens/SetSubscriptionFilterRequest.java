package de.jensvogt.euclid.dto.ens;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Request to replace or remove a subscription's filter.
 *
 * @param ern    ERN of the subscription whose filter is replaced
 * @param filter message attribute name to the regular expression its whole value has to match;
 *               empty removes the filter
 */
public record SetSubscriptionFilterRequest(String ern, Map<String, String> filter) {

    /**
     * Creates a new instance of the Builder for constructing a SetSubscriptionFilterRequest object.
     *
     * @return a new Builder instance for constructing SetSubscriptionFilterRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link SetSubscriptionFilterRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The ERN of the subscription whose filter is replaced.
         */
        private String ern;

        /**
         * The new filter; always sent, since the server reads a missing one as a mistake.
         */
        private Map<String, String> filter = new LinkedHashMap<>();

        /**
         * Sets the ERN of the subscription whose filter is replaced.
         *
         * @param ern the subscription ERN
         * @return the builder instance
         */
        public Builder ern(String ern) {
            this.ern = ern;
            return this;
        }

        /**
         * Sets the new filter: message attribute name to the regular expression its whole value has
         * to match.
         *
         * @param filter the filter; {@code null} or empty removes it
         * @return the builder instance
         */
        public Builder filter(Map<String, String> filter) {
            this.filter = filter == null ? new LinkedHashMap<>() : new LinkedHashMap<>(filter);
            return this;
        }

        /**
         * Builds and returns a new instance of SetSubscriptionFilterRequest using the properties set on the Builder.
         *
         * @return a new SetSubscriptionFilterRequest instance.
         */
        public SetSubscriptionFilterRequest build() {
            return new SetSubscriptionFilterRequest(ern, filter);
        }
    }
}
