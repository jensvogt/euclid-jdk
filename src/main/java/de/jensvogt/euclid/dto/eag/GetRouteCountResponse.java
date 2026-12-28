package de.jensvogt.euclid.dto.eag;

/**
 * How many routes match a filter - the answer to get-route-count.
 * <p>
 * The filter is echoed back because a bare number does not say what it counted. Both
 * {@code prefix} and {@code matchType} are null when every route was counted.
 *
 * @param prefix    the text route IDs were matched against, or null when none was given
 * @param matchType how {@code prefix} was matched ({@code "prefix"}, {@code "endsWith"},
 *                  {@code "contains"} or {@code "regex"}), or null when no prefix was given
 * @param count     the number of matching routes, inactive ones included
 */
public record GetRouteCountResponse(String prefix, String matchType, long count) {
}
