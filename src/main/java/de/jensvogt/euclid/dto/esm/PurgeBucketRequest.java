package de.jensvogt.euclid.dto.esm;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Request to purge a bucket, deleting its objects while leaving the bucket itself in place,
 * optionally restricted to a key prefix or to the keys a regular expression matches.
 *
 * @param ern    the ERN of the bucket to purge
 * @param prefix only objects whose key starts with this prefix are deleted - or, with a
 *               {@code matchType}, the text keys are matched against
 * @param async  whether the server answers as soon as it has taken the work on rather than when it
 *               has finished, which is what a bucket too large to empty within one request wants
 * @param notifySubscribers whether each deleted object is announced to the bucket's subscribers;
 *               null to announce, as a purge always has. Sent as {@code "notify"} and only when it
 *               says something, since the server reads an absent field as true; named longer here
 *               because a record cannot have an accessor called {@code notify()}, which
 *               {@link Object} already declares
 * @param matchType how {@code prefix} is matched: null for a key prefix, in which case the field is
 *               not sent, or {@code "regex"} for a regular expression over the key - the same as
 *               list-objects. The server refuses a match type with an empty {@code prefix}: a
 *               pattern that went missing on the way must not turn into the whole bucket
 */
public record PurgeBucketRequest(String ern, String prefix, boolean async,
                                 @JsonProperty("notify") @JsonInclude(JsonInclude.Include.NON_NULL)
                                 Boolean notifySubscribers,
                                 @JsonInclude(JsonInclude.Include.NON_NULL) String matchType) {

    /**
     * Creates a request that matches {@code prefix} as a key prefix.
     *
     * @param ern               see the record component of the same name
     * @param prefix            see the record component of the same name
     * @param async             see the record component of the same name
     * @param notifySubscribers see the record component of the same name
     */
    public PurgeBucketRequest(String ern, String prefix, boolean async, Boolean notifySubscribers) {
        this(ern, prefix, async, notifySubscribers, null);
    }

    /**
     * Creates a request that announces every deleted object, as a purge always has.
     *
     * @param ern    see the record component of the same name
     * @param prefix see the record component of the same name
     * @param async  see the record component of the same name
     */
    public PurgeBucketRequest(String ern, String prefix, boolean async) {
        this(ern, prefix, async, null, null);
    }

    /**
     * Creates a new instance of the Builder for constructing a PurgeBucketRequest object.
     *
     * @return a new Builder instance for constructing PurgeBucketRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link PurgeBucketRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The ERN of the bucket to purge.
         */
        private String ern = "";

        /**
         * Only objects whose key starts with this prefix are deleted.
         */
        private String prefix = "";

        /**
         * Whether the server answers as soon as it has taken the work on.
         */
        private boolean async;

        /**
         * Whether each deleted object is announced; null to announce.
         */
        private Boolean notifySubscribers;

        /**
         * How the prefix is matched; null for a key prefix.
         */
        private String matchType;

        /**
         * Sets the ERN of the bucket to purge.
         *
         * @param ern the ERN of the bucket to purge
         * @return the builder instance
         */
        public Builder ern(String ern) {
            this.ern = ern;
            return this;
        }

        /**
         * Sets only objects whose key starts with this prefix are deleted.
         *
         * @param prefix only objects whose key starts with this prefix are deleted
         * @return the builder instance
         */
        public Builder prefix(String prefix) {
            this.prefix = prefix;
            return this;
        }

        /**
         * Sets whether the server answers before it has finished removing the objects.
         *
         * @param async whether to purge in the background
         * @return the builder instance
         */
        public Builder async(boolean async) {
            this.async = async;
            return this;
        }

        /**
         * Sets whether each deleted object is announced to the bucket's subscribers.
         *
         * @param notifySubscribers false to purge silently; null or true to announce
         * @return the builder instance
         */
        public Builder notifySubscribers(Boolean notifySubscribers) {
            this.notifySubscribers = notifySubscribers;
            return this;
        }

        /**
         * Sets how the prefix is matched.
         *
         * @param matchType {@code "regex"} for a regular expression over the key; null for a key prefix
         * @return the builder instance
         */
        public Builder matchType(String matchType) {
            this.matchType = matchType;
            return this;
        }

        /**
         * Builds and returns a new instance of PurgeBucketRequest using the properties set on the Builder.
         *
         * @return a new PurgeBucketRequest instance.
         */
        public PurgeBucketRequest build() {
            return new PurgeBucketRequest(ern, prefix, async, notifySubscribers, matchType);
        }
    }
}
