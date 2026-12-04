package de.jensvogt.euclid.dto.esm;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * How a bucket copy started by copy-bucket is getting on, or how it went. A finished copy can be
 * asked after for a week.
 *
 * @param jobId          the copy job's id
 * @param sourceErn      the ERN of the bucket being copied
 * @param targetErn      the ERN of the bucket being copied into
 * @param state          {@code "RUNNING"}, {@code "FINISHED"} or {@code "FAILED"}
 * @param copiedObjects  objects copied so far, directory markers included
 * @param copiedSize     bytes copied so far
 * @param linkedObjects  how many of the copied objects share their file with the source through a
 *                       hard link rather than having their own copy of the bytes
 * @param skippedObjects objects not copied: archived by the source's lifecycle rules, or whose file
 *                       was missing
 * @param lastKey        the last key copied; the next page starts after it. Empty before the first
 * @param started        when the copy was accepted, as an ISO-8601 timestamp
 * @param modified       when the job last made progress, as an ISO-8601 timestamp
 * @param finished       when the copy finished, as an ISO-8601 timestamp; null while it is running
 * @param error          why the copy stopped when it failed; null otherwise
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CopyJobResponse(String jobId, String sourceErn, String targetErn, String state, long copiedObjects,
                              long copiedSize, long linkedObjects, long skippedObjects, String lastKey,
                              String started, String modified, String finished, String error) {

    /**
     * Whether the copy is still going: neither finished nor failed.
     *
     * @return {@code true} while the state is {@code "RUNNING"}
     */
    @JsonIgnore
    public boolean isRunning() {
        return "RUNNING".equals(state);
    }
}
