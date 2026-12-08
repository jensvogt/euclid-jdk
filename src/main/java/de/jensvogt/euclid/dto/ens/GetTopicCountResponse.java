package de.jensvogt.euclid.dto.ens;

/**
 * How many topics match a filter - the answer to get-topic-count.
 * <p>
 * The filter is echoed back because a bare number does not say what it counted. Both
 * {@code prefix} and {@code matchType} are null when every topic was counted.
 *
 * @param prefix    the text topic names were matched against, or null when none was given
 * @param matchType how {@code prefix} was matched ({@code "prefix"}, {@code "endsWith"},
 *                  {@code "contains"} or {@code "regex"}), or null when no prefix was given
 * @param count     the number of matching topics
 */
public record GetTopicCountResponse(String prefix, String matchType, long count) {
}
