package de.jensvogt.euclid.dto.esm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * The answer to copy-bucket: the new bucket, which exists as soon as this is returned, and the job
 * copying the objects into it in the background.
 *
 * @param name          the new bucket's name
 * @param ern           the new bucket's ERN (Entity Resource Name)
 * @param jobId         the id of the copy job, to ask after with
 *                      {@link de.jensvogt.euclid.module.esm.EuclidEsm#getCopyJob(String)}
 * @param sourceObjects how many objects the source bucket held when the copy was accepted - the
 *                      figure the job's {@link CopyJobResponse#copiedObjects()} works towards
 * @param sourceSize    how many bytes the source bucket held when the copy was accepted
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CopyBucketResponse(String name, String ern, String jobId, long sourceObjects, long sourceSize) {
}
