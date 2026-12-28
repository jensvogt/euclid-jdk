package de.jensvogt.euclid.dto.eap;

import de.jensvogt.euclid.dto.eap.model.ApplicationType;
import de.jensvogt.euclid.dto.eap.model.JobRun;

import java.util.List;

/**
 * One page of a JOB application's run history, newest first.
 *
 * @param applicationId the ID of the application
 * @param type          the application's type. Reported so that an empty history reads correctly:
 *                      for a {@link ApplicationType#PROCESS} it means "not kept for this kind of
 *                      application" rather than "never ran"
 * @param runs          the runs on this page, newest first
 * @param total         how many runs the application has in all, across every page - what a
 *                      caller paging through them stops at
 */
public record ListJobRunsResponse(String applicationId, ApplicationType type, List<JobRun> runs, long total) {

    /**
     * Creates a new instance of the Builder for constructing a ListJobRunsResponse object.
     *
     * @return a new Builder instance for constructing ListJobRunsResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link ListJobRunsResponse} instances.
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
         * The application's type.
         */
        private ApplicationType type = ApplicationType.UNKNOWN;

        /**
         * The runs on this page.
         */
        private List<JobRun> runs = List.of();

        /**
         * How many runs the application has in all.
         */
        private long total;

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
         * Sets the application's type.
         *
         * @param type the type the server reported
         * @return the builder instance
         */
        public Builder type(ApplicationType type) {
            this.type = type;
            return this;
        }

        /**
         * Sets the runs on this page.
         *
         * @param runs the runs, newest first
         * @return the builder instance
         */
        public Builder runs(List<JobRun> runs) {
            this.runs = runs;
            return this;
        }

        /**
         * Sets how many runs the application has in all.
         *
         * @param total the total across every page
         * @return the builder instance
         */
        public Builder total(long total) {
            this.total = total;
            return this;
        }

        /**
         * Builds and returns a new instance of ListJobRunsResponse using the properties set on the Builder.
         *
         * @return a new ListJobRunsResponse instance.
         */
        public ListJobRunsResponse build() {
            return new ListJobRunsResponse(applicationId, type, runs, total);
        }
    }
}
