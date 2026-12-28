package de.jensvogt.euclid.dto.esm;

/**
 * The number of objects a bucket holds - the answer to {@code euclid-cli esm get-object-count},
 * either way it is asked.
 *
 * <p>Read from the bucket's stored running total, only {@code ern} and {@code count} are set: the
 * total is always the whole bucket, without directory markers, and {@code source} is null. Counted
 * - exactly, under a prefix or an expression, or with the directory markers - the filter is echoed
 * back too, because a bare number does not say what it counted.
 *
 * @param ern                the ERN of the bucket the count belongs to
 * @param count              the number of objects in the bucket, or matching the filter
 * @param prefix             the prefix or expression the count was taken under; null for the stored
 *                           total
 * @param includeDirectories whether the markers that stand for directories were counted; false for
 *                           the stored total, which never includes them
 * @param matchType          how {@code prefix} was matched, as the server echoed it - {@code "regex"} for
 *                           an expression; null or empty for a plain prefix or the stored total
 * @param source             where a counted figure came from: {@code "counter"}, the bucket's running
 *                           totals, or {@code "count"}, the objects counted; null for the stored total
 *                           and from a server that does not say
 */
public record GetObjectCountResponse(String ern, long count, String prefix, boolean includeDirectories,
                                     String matchType, String source) {

    /**
     * Creates the answer read from the bucket's stored total: no filter, no source.
     *
     * @param ern   see the record component of the same name
     * @param count see the record component of the same name
     */
    public GetObjectCountResponse(String ern, long count) {
        this(ern, count, null, false, null, null);
    }

    /**
     * Creates a new instance of the Builder for constructing a GetObjectCountResponse object.
     *
     * @return a new Builder instance for constructing GetObjectCountResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link GetObjectCountResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The ERN of the bucket the count belongs to.
         */
        private String ern;

        /**
         * The number of objects in the bucket.
         */
        private long count = 0;

        /**
         * The prefix or expression the count was taken under.
         */
        private String prefix;

        /**
         * Whether directory markers were counted.
         */
        private boolean includeDirectories;

        /**
         * How the prefix was matched.
         */
        private String matchType;

        /**
         * Where the figure came from.
         */
        private String source;

        /**
         * Sets the ERN of the bucket the count belongs to.
         *
         * @param ern the ERN of the bucket the count belongs to
         * @return the builder instance
         */
        public Builder ern(String ern) {
            this.ern = ern;
            return this;
        }

        /**
         * Sets the number of objects in the bucket.
         *
         * @param count the number of objects in the bucket
         * @return the builder instance
         */
        public Builder count(long count) {
            this.count = count;
            return this;
        }

        /**
         * Sets the prefix or expression the count was taken under.
         *
         * @param prefix the prefix or expression; null for the stored total
         * @return the builder instance
         */
        public Builder prefix(String prefix) {
            this.prefix = prefix;
            return this;
        }

        /**
         * Sets whether the markers that stand for directories were counted.
         *
         * @param includeDirectories whether directory markers were counted
         * @return the builder instance
         */
        public Builder includeDirectories(boolean includeDirectories) {
            this.includeDirectories = includeDirectories;
            return this;
        }

        /**
         * Sets how the prefix was matched.
         *
         * @param matchType the match type the server echoed
         * @return the builder instance
         */
        public Builder matchType(String matchType) {
            this.matchType = matchType;
            return this;
        }

        /**
         * Sets where the figure came from.
         *
         * @param source {@code "counter"} or {@code "count"}; null when the server does not say
         * @return the builder instance
         */
        public Builder source(String source) {
            this.source = source;
            return this;
        }

        /**
         * Builds and returns a new instance of GetObjectCountResponse using the properties set on the Builder.
         *
         * @return a new GetObjectCountResponse instance.
         */
        public GetObjectCountResponse build() {
            return new GetObjectCountResponse(ern, count, prefix, includeDirectories, matchType, source);
        }
    }
}
