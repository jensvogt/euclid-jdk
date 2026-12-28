package de.jensvogt.euclid.dto.eap;

import de.jensvogt.euclid.dto.eap.model.LogBatch;
import de.jensvogt.euclid.dto.eap.model.LogEntry;
import de.jensvogt.euclid.dto.eap.model.LogTarget;

import java.util.ArrayList;
import java.util.List;

/**
 * The last lines an application's instances wrote, as
 * {@link de.jensvogt.euclid.module.eap.EuclidEap#tailLogs} collects them - the equivalent of
 * {@code euclid eap logs} without {@code --follow}.
 *
 * @param applicationId the application the lines came from
 * @param targets       every instance the request covered, including those whose node was not
 *                      connected to the gateway and so sent nothing - see {@link #skipped()}
 * @param batches       the backlog batches in the order they arrived, each naming its instance.
 *                      Kept as batches rather than merged into one list by time, because instances
 *                      on different machines do not share a clock to merge by
 * @param dropped       how many batches the gateway reported dropping because the connection was
 *                      not reading fast enough; 0 when the backlog arrived whole
 */
public record ApplicationLogsResponse(String applicationId, List<LogTarget> targets, List<LogBatch> batches,
                                      long dropped) {

    /**
     * The instances that were covered but could not be read, because the worker node they run on
     * was not connected to the gateway. The CLI warns about each of these; they are not an error,
     * since every other instance's lines are still here.
     *
     * @return the unavailable targets, possibly empty
     */
    public List<LogTarget> skipped() {
        List<LogTarget> skipped = new ArrayList<>();
        for (LogTarget target : targets) {
            if (!target.available()) {
                skipped.add(target);
            }
        }
        return skipped;
    }

    /**
     * Every line of one instance, oldest first.
     *
     * @param instanceId the instance's ID
     * @return its lines, or an empty list if it sent none
     */
    public List<LogEntry> entries(String instanceId) {
        List<LogEntry> entries = new ArrayList<>();
        for (LogBatch batch : batches) {
            if (batch.instanceId().equals(instanceId)) {
                entries.addAll(batch.entries());
            }
        }
        return entries;
    }

    /**
     * Creates a new instance of the Builder for constructing an ApplicationLogsResponse object.
     *
     * @return a new Builder instance for constructing ApplicationLogsResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link ApplicationLogsResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The application the lines came from.
         */
        private String applicationId;

        /**
         * Every instance the request covered.
         */
        private List<LogTarget> targets = List.of();

        /**
         * The backlog batches in arrival order.
         */
        private List<LogBatch> batches = List.of();

        /**
         * How many batches the gateway dropped.
         */
        private long dropped;

        /**
         * Sets the application the lines came from.
         *
         * @param applicationId the ID of the application
         * @return the builder instance
         */
        public Builder applicationId(String applicationId) {
            this.applicationId = applicationId;
            return this;
        }

        /**
         * Sets the instances the request covered.
         *
         * @param targets the targets the acknowledgement listed
         * @return the builder instance
         */
        public Builder targets(List<LogTarget> targets) {
            this.targets = targets;
            return this;
        }

        /**
         * Sets the backlog batches.
         *
         * @param batches the batches in arrival order
         * @return the builder instance
         */
        public Builder batches(List<LogBatch> batches) {
            this.batches = batches;
            return this;
        }

        /**
         * Sets how many batches the gateway dropped.
         *
         * @param dropped the number dropped
         * @return the builder instance
         */
        public Builder dropped(long dropped) {
            this.dropped = dropped;
            return this;
        }

        /**
         * Builds and returns a new instance of ApplicationLogsResponse using the properties set on the Builder.
         *
         * @return a new ApplicationLogsResponse instance.
         */
        public ApplicationLogsResponse build() {
            return new ApplicationLogsResponse(applicationId, targets, batches, dropped);
        }
    }
}
