package de.jensvogt.euclid.dto.ens;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Request to list the emails a topic's EMAIL subscriptions have not sent yet, or could not.
 *
 * @param topicErn ERN of the topic
 * @param status   only "PENDING", "SENDING" or "FAILED" emails; {@code null} or empty for all of them
 * @param limit    the most emails to list, newest first; the server clamps it to 1..1000
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ListEmailsRequest(String topicErn, String status, long limit) {

    /**
     * Creates a new instance of the Builder for constructing a ListEmailsRequest object.
     *
     * @return a new Builder instance for constructing ListEmailsRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link ListEmailsRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The ERN of the topic.
         */
        private String topicErn;

        /**
         * The status listed emails have, or {@code null} for all of them.
         */
        private String status;

        /**
         * The most emails to list.
         */
        private long limit = 100;

        /**
         * Sets the ERN of the topic.
         *
         * @param topicErn the topic ERN
         * @return the builder instance
         */
        public Builder topicErn(String topicErn) {
            this.topicErn = topicErn;
            return this;
        }

        /**
         * Sets the status listed emails have.
         *
         * @param status "PENDING", "SENDING" or "FAILED"; {@code null} or empty for all of them
         * @return the builder instance
         */
        public Builder status(String status) {
            this.status = status;
            return this;
        }

        /**
         * Sets the most emails to list, newest first.
         *
         * @param limit the limit; the server clamps it to 1..1000
         * @return the builder instance
         */
        public Builder limit(long limit) {
            this.limit = limit;
            return this;
        }

        /**
         * Builds and returns a new instance of ListEmailsRequest using the properties set on the Builder.
         *
         * @return a new ListEmailsRequest instance.
         */
        public ListEmailsRequest build() {
            return new ListEmailsRequest(topicErn, status, limit);
        }
    }
}
