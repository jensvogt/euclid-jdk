package de.jensvogt.euclid.dto.eap;

/**
 * What to ask the gateway's log relay for: one application's output, from one instance or all.
 *
 * @param applicationId the application whose output is wanted, resolved in the session's namespace
 * @param instanceId    only this instance; empty or {@code null} for every instance of the
 *                      application. An instance that is not the application's is refused with 404
 * @param lines         how many lines of backlog each instance sends before its live output, at
 *                      most {@link #MAX_LINES}. More is clamped rather than refused by the server:
 *                      asking for more than there is is a normal thing for a viewer to do, and the
 *                      answer is "all of it"
 */
public record LogsSubscribeRequest(String applicationId, String instanceId, long lines) {

    /**
     * The backlog the gateway sends when none is asked for, and what the builder starts from.
     */
    public static final long DEFAULT_LINES = 200;

    /**
     * The most backlog lines per instance the gateway sends, however many are asked for.
     */
    public static final long MAX_LINES = 2000;

    /**
     * Creates a new instance of the Builder for constructing a LogsSubscribeRequest object.
     *
     * @return a new Builder instance for constructing LogsSubscribeRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link LogsSubscribeRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The application whose output is wanted.
         */
        private String applicationId;

        /**
         * Only this instance, or empty for all of them.
         */
        private String instanceId = "";

        /**
         * Lines of backlog per instance.
         */
        private long lines = DEFAULT_LINES;

        /**
         * Sets the application whose output is wanted.
         *
         * @param applicationId the ID of the application
         * @return the builder instance
         */
        public Builder applicationId(String applicationId) {
            this.applicationId = applicationId;
            return this;
        }

        /**
         * Narrows the subscription to one instance.
         *
         * @param instanceId the instance's ID; empty or {@code null} for every instance
         * @return the builder instance
         */
        public Builder instanceId(String instanceId) {
            this.instanceId = instanceId;
            return this;
        }

        /**
         * Sets how many lines of backlog each instance sends.
         *
         * @param lines lines per instance; 0 for none, which is live output only
         * @return the builder instance
         */
        public Builder lines(long lines) {
            this.lines = lines;
            return this;
        }

        /**
         * Builds and returns a new instance of LogsSubscribeRequest using the properties set on the Builder.
         *
         * @return a new LogsSubscribeRequest instance.
         */
        public LogsSubscribeRequest build() {
            return new LogsSubscribeRequest(applicationId, instanceId, lines);
        }
    }
}
