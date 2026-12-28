package de.jensvogt.euclid.dto.eap.model;

/**
 * One run of a {@link ApplicationType#JOB} application: one process, from its start to its end.
 *
 * <p>A run that failed and was retried shows as one row per attempt, all sharing the
 * {@link #instanceId()} of the slot they ran in - which is why {@link #runId()} rather than the
 * instance is what names a row, and what
 * {@link de.jensvogt.euclid.module.eap.EuclidEap#deleteJobRun} takes. A
 * {@link ApplicationType#PROCESS} keeps no runs at all: its starts and stops are its uptime, which
 * the instance record already says.
 *
 * @param runId      the run's own identifier, the only field that names exactly one row
 * @param instanceId the slot the run's process ran in
 * @param node       the worker node it ran on; empty when the manager ran it itself
 * @param host       the host the process ran on
 * @param pid        the process ID it ran as, or -1 if it was never reported
 * @param state      how it ended - {@code COMPLETED}, {@code CRASHED}, {@code OOM_KILLED},
 *                   {@code STOPPED}, {@code LOST} (its end was never reported, typically because
 *                   the worker restarted under it) - or {@code RUNNING} while it still runs
 * @param startedAt  ISO8601 timestamp of the process's start
 * @param endedAt    ISO8601 timestamp of its end, or {@code null} while it runs: the server leaves
 *                   the field out rather than send an empty string a client would have to know
 *                   means "not yet"
 * @param elapsedMs  how long it ran, in milliseconds; for a run still going, how long it has run
 *                   so far
 * @param exit       how the process exited as the worker described it, e.g. an exit code or a
 *                   signal; {@code null} when nothing was reported
 */
public record JobRun(String runId, String instanceId, String node, String host, long pid, String state,
                     String startedAt, String endedAt, long elapsedMs, String exit) {

    /**
     * Whether the run is still going, decided by the absence of an end rather than by
     * {@link #state()}: the end is what clear-job-history and delete-job-run look at when they keep
     * or refuse a run, so this is the same answer they would give.
     *
     * @return {@code true} if the run has not ended
     */
    public boolean running() {
        return endedAt == null;
    }
}
