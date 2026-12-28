package de.jensvogt.euclid.dto.eap;

/**
 * Response returned after one run has been removed from a JOB application's history.
 *
 * @param applicationId the ID of the application
 * @param runId         the run that was removed
 * @param deleted       whether it was removed; always {@code true} on a successful answer, since a
 *                      run that is not there is HTTP 404 and one still running is HTTP 409
 */
public record DeleteJobRunResponse(String applicationId, String runId, boolean deleted) {

    /**
     * Creates a new instance of the Builder for constructing a DeleteJobRunResponse object.
     *
     * @return a new Builder instance for constructing DeleteJobRunResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link DeleteJobRunResponse} instances.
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
         * The run that was removed.
         */
        private String runId;

        /**
         * Whether it was removed.
         */
        private boolean deleted;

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
         * Sets the run that was removed.
         *
         * @param runId the run's ID
         * @return the builder instance
         */
        public Builder runId(String runId) {
            this.runId = runId;
            return this;
        }

        /**
         * Sets whether the run was removed.
         *
         * @param deleted whether it was removed
         * @return the builder instance
         */
        public Builder deleted(boolean deleted) {
            this.deleted = deleted;
            return this;
        }

        /**
         * Builds and returns a new instance of DeleteJobRunResponse using the properties set on the Builder.
         *
         * @return a new DeleteJobRunResponse instance.
         */
        public DeleteJobRunResponse build() {
            return new DeleteJobRunResponse(applicationId, runId, deleted);
        }
    }
}
