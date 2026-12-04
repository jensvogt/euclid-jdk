package de.jensvogt.euclid.dto.eam;

import de.jensvogt.euclid.dto.Metadata;
import de.jensvogt.euclid.dto.eam.model.UserGroup;

/**
 * Response returned after copying a user group: the new group, as {@code get-user-group} would
 * report it, and how much came along with it.
 *
 * @param metadata   the caller identity the server resolved the request to
 * @param userGroup  the new group, members included
 * @param copiedFrom the name of the group that was copied
 * @param members    how many members the new group has
 * @param grants     how many role grants were copied
 */
public record CopyUserGroupResponse(Metadata metadata, UserGroup userGroup, String copiedFrom, long members, long grants) {

    /**
     * Creates a new instance of the Builder for constructing a CopyUserGroupResponse object.
     *
     * @return a new Builder instance for constructing CopyUserGroupResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link CopyUserGroupResponse} instances.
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
         * The new group.
         */
        private UserGroup userGroup;

        /**
         * The name of the group that was copied.
         */
        private String copiedFrom;

        /**
         * How many members the new group has.
         */
        private long members;

        /**
         * How many role grants were copied.
         */
        private long grants;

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
         * Sets the new group.
         *
         * @param userGroup the new group
         * @return the builder instance
         */
        public Builder userGroup(UserGroup userGroup) {
            this.userGroup = userGroup;
            return this;
        }

        /**
         * Sets the name of the group that was copied.
         *
         * @param copiedFrom the name of the group that was copied
         * @return the builder instance
         */
        public Builder copiedFrom(String copiedFrom) {
            this.copiedFrom = copiedFrom;
            return this;
        }

        /**
         * Sets how many members the new group has.
         *
         * @param members how many members the new group has
         * @return the builder instance
         */
        public Builder members(long members) {
            this.members = members;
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
         * Builds and returns a new instance of CopyUserGroupResponse using the properties set on the Builder.
         *
         * @return a new CopyUserGroupResponse instance.
         */
        public CopyUserGroupResponse build() {
            return new CopyUserGroupResponse(metadata, userGroup, copiedFrom, members, grants);
        }
    }
}
