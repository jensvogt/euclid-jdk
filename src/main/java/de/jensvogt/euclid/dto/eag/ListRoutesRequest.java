package de.jensvogt.euclid.dto.eag;

/**
 * Request to list the gateway's routes, and to count them - get-route-count reads the same two
 * fields the same way, so a count and the list it stands for agree.
 *
 * <p>The prefix filters on the route's <em>ID</em>, not on its path - the name every listing and the
 * console's filter box show, so that a filter typed against what is on screen finds it. It is
 * matched literally rather than as a pattern, so {@code orders.v1} does not also match
 * {@code ordersXv1} - unless {@code matchType} asks for a regular expression, which is the one way
 * to have the text read as a pattern.
 *
 * <p>There is no paging here: the route table is a piece of configuration somebody wrote, not a
 * data set, and an installation with enough routes for a page boundary to matter would be one
 * nobody could reason about anyway.
 *
 * @param prefix    the text route IDs are matched against; empty returns all of them. Despite
 *                  the name it is only a prefix under the default {@code matchType}
 * @param matchType how {@code prefix} is matched: {@code "prefix"}, {@code "endsWith"},
 *                  {@code "contains"} or {@code "regex"}, or {@code null} for {@code "prefix"},
 *                  which is what every listing did before the field existed. Anything else - and a
 *                  regular expression that does not compile - is refused with 400 rather than
 *                  reaching the database as a 500
 */
public record ListRoutesRequest(String prefix, String matchType) {

    /**
     * Creates a new instance of the Builder for constructing a ListRoutesRequest object.
     *
     * @return a new Builder instance for constructing ListRoutesRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link ListRoutesRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * Only routes whose route ID starts with this are returned.
         */
        private String prefix = "";

        /**
         * How the prefix is matched; null for a plain prefix match.
         */
        private String matchType;

        /**
         * Sets the route ID prefix to filter by.
         *
         * @param prefix the route ID prefix
         * @return the builder instance
         */
        public Builder prefix(String prefix) {
            this.prefix = prefix;
            return this;
        }

        /**
         * Sets how the prefix text is matched against each route ID.
         *
         * @param matchType {@code "prefix"}, {@code "endsWith"}, {@code "contains"} or
         *                  {@code "regex"}; {@code null} for {@code "prefix"}. Every type but
         *                  {@code "regex"} treats the text as a literal
         * @return the builder instance
         */
        public Builder matchType(String matchType) {
            this.matchType = matchType;
            return this;
        }

        /**
         * Builds and returns a new instance of ListRoutesRequest using the properties set on the Builder.
         *
         * @return a new ListRoutesRequest instance.
         */
        public ListRoutesRequest build() {
            return new ListRoutesRequest(prefix, matchType);
        }
    }
}
