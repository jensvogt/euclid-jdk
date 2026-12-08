package de.jensvogt.euclid.dto.esm;

/**
 * How many buckets match a filter - the answer to get-bucket-count.
 * <p>
 * The filter is echoed back because a bare number does not say what it counted. Both
 * {@code prefix} and {@code matchType} are null when every bucket was counted.
 *
 * @param prefix          the text bucket names were matched against, or null when none was given
 * @param matchType       how {@code prefix} was matched ({@code "prefix"}, {@code "endsWith"},
 *                        {@code "contains"} or {@code "regex"}), or null when no prefix was given
 * @param includeInternal whether euclid's own buckets were asked for; honoured for administrators only
 * @param count           the number of matching buckets
 */
public record GetBucketCountResponse(String prefix, String matchType, boolean includeInternal, long count) {
}
