package de.jensvogt.euclid.dto.eam;

import de.jensvogt.euclid.dto.Metadata;
import de.jensvogt.euclid.dto.eam.model.User;

/**
 * Response returned after copying a user: the new user, as {@code get-user} would report them,
 * and how much came along with them.
 *
 * @param metadata   the caller identity the server resolved the request to
 * @param user       the new user
 * @param copiedFrom the id of the user that was copied
 * @param grants     how many role grants were copied
 * @param groups     how many user group memberships were copied
 */
public record CopyUserResponse(Metadata metadata, User user, String copiedFrom, long grants, long groups) {

    /**
     * Creates a new instance of the Builder for constructing a CopyUserResponse object.
     *
     * @return a new Builder instance for constructing CopyUserResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link CopyUserResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The caller identity the server resolved the request to.
         */
        private Metadata metadata;

        /**
         * The new user.
         */
        private User user;

        /**
         * The id of the user that was copied.
         */
        private String copiedFrom;

        /**
         * How many role grants were copied.
         */
        private long grants;

        /**
         * How many user group memberships were copied.
         */
        private long groups;

        /**
         * Sets the caller identity the server resolved the request to.
         *
         * @param metadata the caller identity the server resolved the request to
         * @return the builder instance
         */
        public Builder metadata(Metadata metadata) {
            this.metadata = metadata;
            return this;
        }

        /**
         * Sets the new user.
         *
         * @param user the new user
         * @return the builder instance
         */
        public Builder user(User user) {
            this.user = user;
            return this;
        }

        /**
         * Sets the id of the user that was copied.
         *
         * @param copiedFrom the id of the user that was copied
         * @return the builder instance
         */
        public Builder copiedFrom(String copiedFrom) {
            this.copiedFrom = copiedFrom;
            return this;
        }

        /**
         * Sets how many role grants were copied.
         *
         * @param grants how many role grants were copied
         * @return the builder instance
         */
        public Builder grants(long grants) {
            this.grants = grants;
            return this;
        }

        /**
         * Sets how many user group memberships were copied.
         *
         * @param groups how many user group memberships were copied
         * @return the builder instance
         */
        public Builder groups(long groups) {
            this.groups = groups;
            return this;
        }

        /**
         * Builds and returns a new instance of CopyUserResponse using the properties set on the Builder.
         *
         * @return a new CopyUserResponse instance.
         */
        public CopyUserResponse build() {
            return new CopyUserResponse(metadata, user, copiedFrom, grants, groups);
        }
    }
}
