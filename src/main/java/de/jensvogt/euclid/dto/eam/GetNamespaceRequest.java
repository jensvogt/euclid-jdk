package de.jensvogt.euclid.dto.eam;

/**
 * Request for one namespace, by account ID and name or by ERN.
 * <p>
 * A namespace's name is unique only within its account, so the name alone names nothing: it is
 * the pair, or the ERN that carries both. Either the pair or the ERN is sent, and the other is left
 * empty; the server refuses a name without an account (or the other way round) with HTTP 400.
 *
 * @param accountId the account the namespace belongs to, or empty when it is named by ERN instead
 * @param name      the namespace name, or empty when it is named by ERN instead
 * @param ern       the namespace's ERN, used when no account ID and name are given
 */
public record GetNamespaceRequest(String accountId, String name, String ern) {

    /**
     * Creates a new instance of the Builder for constructing a GetNamespaceRequest object.
     *
     * @return a new Builder instance for constructing GetNamespaceRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link GetNamespaceRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The account the namespace belongs to.
         */
        private String accountId = "";

        /**
         * The namespace name.
         */
        private String name = "";

        /**
         * The namespace's ERN.
         */
        private String ern = "";

        /**
         * Sets the account the namespace belongs to.
         *
         * @param accountId the account ID
         * @return the builder instance
         */
        public Builder accountId(String accountId) {
            this.accountId = accountId;
            return this;
        }

        /**
         * Sets the namespace name, unique within {@link #accountId(String)}.
         *
         * @param name the namespace name
         * @return the builder instance
         */
        public Builder name(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the ERN of the namespace, which names it without an account ID and name.
         *
         * @param ern the namespace's ERN
         * @return the builder instance
         */
        public Builder ern(String ern) {
            this.ern = ern;
            return this;
        }

        /**
         * Builds and returns a new instance of GetNamespaceRequest using the properties set on the Builder.
         *
         * @return a new GetNamespaceRequest instance.
         */
        public GetNamespaceRequest build() {
            return new GetNamespaceRequest(accountId, name, ern);
        }
    }
}
