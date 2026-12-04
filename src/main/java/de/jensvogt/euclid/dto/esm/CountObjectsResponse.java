package de.jensvogt.euclid.dto.esm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * How many objects a bucket holds under a prefix, counted at the moment of asking.
 *
 * <p>Not to be confused with {@link GetObjectCountResponse}, which carries the bucket's stored
 * running total instead. This one is the answer to a query: exact, and narrowable to a prefix.
 *
 * @param ern                the ERN of the bucket the count belongs to
 * @param prefix             the prefix the count was taken under, echoed back because a bare
 *                           number does not say what it counted
 * @param includeDirectories whether the markers that stand for directories were counted
 * @param count              the number of matching objects
 * @param matchType          how {@code prefix} was matched, echoed as the request said it - {@code "regex"}
 *                           for an expression; null or empty for a plain prefix, and null from a server
 *                           that predates matching anything but a prefix
 * @param source             where the figure came from: {@code "counter"}, the bucket's running totals,
 *                           for the whole bucket; {@code "count"}, the objects counted, for a prefix or an
 *                           expression. Null from a server that does not say
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CountObjectsResponse(String ern, String prefix, boolean includeDirectories, long count,
                                   String matchType, String source) {

    /**
     * Creates a response without the match type and source, which read as null.
     *
     * @param ern                see the record component of the same name
     * @param prefix             see the record component of the same name
     * @param includeDirectories see the record component of the same name
     * @param count              see the record component of the same name
     */
    public CountObjectsResponse(String ern, String prefix, boolean includeDirectories, long count) {
        this(ern, prefix, includeDirectories, count, null, null);
    }
}
