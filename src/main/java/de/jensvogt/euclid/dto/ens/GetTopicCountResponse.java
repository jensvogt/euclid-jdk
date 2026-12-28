package de.jensvogt.euclid.dto.ens;

/**
 * The number of topics a get-topic-count found, with the filter it counted by echoed back, because a
 * bare number does not say what it counted.
 *
 * @param prefix    the text topic names were matched against; {@code null} when every topic was counted
 * @param matchType how {@code prefix} was matched, {@code "prefix"} or {@code "regex"}; {@code null}
 *                  when every topic was counted
 * @param count     the number of matching topics
 */
public record GetTopicCountResponse(String prefix, String matchType, long count) {

    /**
     * Creates a new instance of the Builder for constructing a GetTopicCountResponse object.
     *
     * @return a new Builder instance for constructing GetTopicCountResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link GetTopicCountResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The text topic names were matched against.
         */
        private String prefix;

        /**
         * How the prefix was matched.
         */
        private String matchType;

        /**
         * The number of matching topics.
         */
        private long count;

        /**
         * Sets the text topic names were matched against.
         *
         * @param prefix the prefix or regular expression
         * @return the builder instance
         */
        public Builder prefix(String prefix) {
            this.prefix = prefix;
            return this;
        }

        /**
         * Sets how the prefix was matched.
         *
         * @param matchType {@code "prefix"} or {@code "regex"}
         * @return the builder instance
         */
        public Builder matchType(String matchType) {
            this.matchType = matchType;
            return this;
        }

        /**
         * Sets the number of matching topics.
         *
         * @param count the count
         * @return the builder instance
         */
        public Builder count(long count) {
            this.count = count;
            return this;
        }

        /**
         * Builds and returns a new instance of GetTopicCountResponse using the properties set on the Builder.
         *
         * @return a new GetTopicCountResponse instance.
         */
        public GetTopicCountResponse build() {
            return new GetTopicCountResponse(prefix, matchType, count);
        }
    }
}
