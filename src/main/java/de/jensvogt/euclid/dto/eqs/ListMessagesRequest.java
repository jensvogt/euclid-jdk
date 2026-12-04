package de.jensvogt.euclid.dto.eqs;

/**
 * Request to list the messages of a queue, optionally filtered by body and paginated.
 *
 * @param queueErn      the ERN of the queue whose messages are listed
 * @param prefix        only messages whose body matches this are returned, the way {@code matchType} says;
 *                      empty means no filter
 * @param matchType     how {@code prefix} is matched against the body: {@code "prefix"}, {@code "endsWith"},
 *                      {@code "contains"} or {@code "regex"}; empty means {@code "prefix"}, and every type
 *                      but {@code "regex"} takes the text literally
 * @param pageSize      the maximum number of messages to return in a single page
 * @param pageIndex     the zero-based index of the page to return
 * @param sortColumn    the name of the column results are sorted by
 * @param sortDirection the sort direction, {@code "asc"} or {@code "desc"}
 */
public record ListMessagesRequest(String queueErn, String prefix, String matchType, long pageSize, long pageIndex,
                                  String sortColumn, String sortDirection) {

    /**
     * Creates an unfiltered request - the shape this record had before the body filter existed,
     * kept so code that built one directly still compiles.
     *
     * @param queueErn      the ERN of the queue whose messages are listed
     * @param pageSize      the maximum number of messages to return in a single page
     * @param pageIndex     the zero-based index of the page to return
     * @param sortColumn    the name of the column results are sorted by
     * @param sortDirection the sort direction, {@code "asc"} or {@code "desc"}
     */
    public ListMessagesRequest(String queueErn, long pageSize, long pageIndex, String sortColumn, String sortDirection) {
        this(queueErn, "", "", pageSize, pageIndex, sortColumn, sortDirection);
    }

    /**
     * Creates a new instance of the Builder for constructing a ListMessagesRequest object.
     *
     * @return a new Builder instance for constructing ListMessagesRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link ListMessagesRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The ERN of the queue whose messages are listed.
         */
        private String queueErn = "";

        /**
         * Only messages whose body matches this are returned; empty means no filter.
         */
        private String prefix = "";

        /**
         * How {@code prefix} is matched; empty is the server's default, {@code "prefix"}.
         */
        private String matchType = "";

        /**
         * The maximum number of messages to return in a single page.
         */
        private long pageSize = 10;

        /**
         * The zero-based index of the page to return.
         */
        private long pageIndex = 0;

        /**
         * The name of the column results are sorted by.
         */
        private String sortColumn = "created";

        /**
         * The sort direction, {@code "asc"} or {@code "desc"}.
         */
        private String sortDirection = "asc";

        /**
         * Sets the ERN of the queue whose messages are listed.
         *
         * @param queueErn the ERN of the queue whose messages are listed
         * @return the builder instance
         */
        public Builder queueErn(String queueErn) {
            this.queueErn = queueErn;
            return this;
        }

        /**
         * Sets the text a message body has to match to be listed.
         *
         * <p>Matched against the body as {@link #matchType(String)} says. The server looks at every
         * message of the queue to answer, so a filtered listing of a large queue is slow;
         * {@code total} in the answer counts the matching messages.
         *
         * @param prefix the text to match, {@code null} or empty for no filter
         * @return the builder instance
         */
        public Builder prefix(String prefix) {
            this.prefix = prefix == null ? "" : prefix;
            return this;
        }

        /**
         * Sets how {@code prefix} is matched against message bodies.
         *
         * <p>Named by the server rather than by an enum here, so a match type a newer server adds
         * can be asked for without waiting for this client to learn it; one the server does not
         * know is refused with HTTP 400 rather than silently treated as a prefix. A {@code "regex"}
         * is matched by MongoDB (PCRE) and finds bodies containing a match anywhere unless anchored
         * with {@code ^} or {@code $}.
         *
         * @param matchType {@code "prefix"}, {@code "endsWith"}, {@code "contains"} or {@code "regex"};
         *                  {@code null} or empty means {@code "prefix"}
         * @return the builder instance
         */
        public Builder matchType(String matchType) {
            this.matchType = matchType == null ? "" : matchType;
            return this;
        }

        /**
         * Sets the maximum number of messages to return in a single page.
         *
         * @param pageSize the maximum number of messages to return in a single page
         * @return the builder instance
         */
        public Builder pageSize(long pageSize) {
            this.pageSize = pageSize;
            return this;
        }

        /**
         * Sets the zero-based index of the page to return.
         *
         * @param pageIndex the zero-based index of the page to return
         * @return the builder instance
         */
        public Builder pageIndex(long pageIndex) {
            this.pageIndex = pageIndex;
            return this;
        }

        /**
         * Sets the name of the column results are sorted by.
         *
         * @param sortColumn the name of the column results are sorted by
         * @return the builder instance
         */
        public Builder sortColumn(String sortColumn) {
            this.sortColumn = sortColumn;
            return this;
        }

        /**
         * Sets the sort direction, {@code "asc"} or {@code "desc"}.
         *
         * @param sortDirection the sort direction, {@code "asc"} or {@code "desc"}
         * @return the builder instance
         */
        public Builder sortDirection(String sortDirection) {
            this.sortDirection = sortDirection;
            return this;
        }

        /**
         * Builds and returns a new instance of ListMessagesRequest using the properties set on the Builder.
         *
         * @return a new ListMessagesRequest instance.
         */
        public ListMessagesRequest build() {
            return new ListMessagesRequest(queueErn, prefix, matchType, pageSize, pageIndex, sortColumn, sortDirection);
        }
    }
}
