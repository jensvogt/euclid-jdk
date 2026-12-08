package de.jensvogt.euclid.dto.eqs;

/**
 * How many queues match a filter - the answer to get-queue-count.
 * <p>
 * The filter is echoed back because a bare number does not say what it counted. Both
 * {@code prefix} and {@code matchType} are null when every queue was counted.
 *
 * @param prefix          the text queue names were matched against, or null when none was given
 * @param matchType       how {@code prefix} was matched ({@code "prefix"}, {@code "endsWith"},
 *                        {@code "contains"} or {@code "regex"}), or null when no prefix was given
 * @param includeInternal whether euclid's own queues were asked for; honoured for administrators only
 * @param count           the number of matching queues
 */
public record GetQueueCountResponse(String prefix, String matchType, boolean includeInternal, long count) {
}
