package de.jensvogt.euclid.dto.eam;

/**
 * Request to create a new user group that is everything an existing one is, under another name.
 * <p>
 * Copied server-side: the account, region and description, every member, and every role grant the
 * group holds (same role, namespaces and resources, recorded as granted by the caller). Not
 * copied: the name, the ERN built from it, and what a name means - a copy of the administrators
 * group has its members and grants and makes nobody an administrator.
 *
 * @param name    the group to copy, by name or by ERN
 * @param newName the new group's name; a name, not an ERN
 */
public record CopyUserGroupRequest(String name, String newName) {

    /**
     * Creates a new instance of the Builder for constructing a CopyUserGroupRequest object.
     *
     * @return a new Builder instance for constructing CopyUserGroupRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link CopyUserGroupRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The group to copy, by name or by ERN.
         */
        private String name;

        /**
         * The new group's name.
         */
        private String newName;

        /**
         * Sets the group to copy.
         *
         * @param name the group's name, or its ERN
         * @return the builder instance
         */
        public Builder name(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the new group's name.
         *
         * @param newName the new group's name; refused if a group of that name already exists
         * @return the builder instance
         */
        public Builder newName(String newName) {
            this.newName = newName;
            return this;
        }

        /**
         * Builds and returns a new instance of CopyUserGroupRequest using the properties set on the Builder.
         *
         * @return a new CopyUserGroupRequest instance.
         */
        public CopyUserGroupRequest build() {
            return new CopyUserGroupRequest(name, newName);
        }
    }
}
