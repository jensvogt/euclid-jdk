package de.jensvogt.euclid.dto.eap;

/**
 * Response returned after a JOB application's run history has been cleared.
 *
 * @param applicationId the ID of the application
 * @param removed       how many ended runs were removed. A run still RUNNING is never among them:
 *                      it is kept so that its end, when the worker reports it, still has a row to
 *                      close
 */
public record ClearJobHistoryResponse(String applicationId, long removed) {

    /**
     * Creates a new instance of the Builder for constructing a ClearJobHistoryResponse object.
     *
     * @return a new Builder instance for constructing ClearJobHistoryResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link ClearJobHistoryResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The ID of the application.
         */
        private String applicationId;

        /**
         * How many ended runs were removed.
         */
        private long removed;

        /**
         * Sets the ID of the application.
         *
         * @param applicationId the ID of the application
         * @return the builder instance
         */
        public Builder applicationId(String applicationId) {
            this.applicationId = applicationId;
            return this;
        }

        /**
         * Sets how many ended runs were removed.
         *
         * @param removed the number of runs removed
         * @return the builder instance
         */
        public Builder removed(long removed) {
            this.removed = removed;
            return this;
        }

        /**
         * Builds and returns a new instance of ClearJobHistoryResponse using the properties set on the Builder.
         *
         * @return a new ClearJobHistoryResponse instance.
         */
        public ClearJobHistoryResponse build() {
            return new ClearJobHistoryResponse(applicationId, removed);
        }
    }
}
