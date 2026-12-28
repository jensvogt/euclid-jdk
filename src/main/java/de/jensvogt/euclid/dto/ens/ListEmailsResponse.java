package de.jensvogt.euclid.dto.ens;

import de.jensvogt.euclid.dto.ens.model.Email;

import java.util.ArrayList;
import java.util.List;

/**
 * Response returned from list-emails. An empty list means every email went out.
 *
 * @param emails the emails not sent yet, or given up on, newest first
 * @param total  the number of emails in this answer
 */
public record ListEmailsResponse(List<Email> emails, long total) {

    /**
     * Creates a new instance of the Builder for constructing a ListEmailsResponse object.
     *
     * @return a new Builder instance for constructing ListEmailsResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link ListEmailsResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The emails.
         */
        private List<Email> emails = new ArrayList<>();

        /**
         * The number of emails.
         */
        private long total;

        /**
         * Sets the emails.
         *
         * @param emails the emails
         * @return the builder instance
         */
        public Builder emails(List<Email> emails) {
            this.emails = emails;
            return this;
        }

        /**
         * Sets the number of emails.
         *
         * @param total the number of emails
         * @return the builder instance
         */
        public Builder total(long total) {
            this.total = total;
            return this;
        }

        /**
         * Builds and returns a new instance of ListEmailsResponse using the properties set on the Builder.
         *
         * @return a new ListEmailsResponse instance.
         */
        public ListEmailsResponse build() {
            return new ListEmailsResponse(emails, total);
        }
    }
}
