package de.jensvogt.euclid.dto.eam;

/**
 * Request to create a new user who stands where an existing one stands.
 * <p>
 * Copied server-side: the account and region, whether login is enabled, every role grant the
 * user holds (same role, namespaces and resources, recorded as granted by the caller) and
 * membership of every user group they are in. Not copied: the user id and password, which are the
 * new user's own; the email, which is unique across users and so has to be given here; and the
 * access keys, federated identity and sessions.
 *
 * @param userId    the user to copy
 * @param newUserId the new user's id
 * @param password  the new user's password
 * @param email     the new user's email address; must not be used by anybody else
 */
public record CopyUserRequest(String userId, String newUserId, String password, String email) {

    /**
     * Creates a new instance of the Builder for constructing a CopyUserRequest object.
     *
     * @return a new Builder instance for constructing CopyUserRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link CopyUserRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The user to copy.
         */
        private String userId;

        /**
         * The new user's id.
         */
        private String newUserId;

        /**
         * The new user's password.
         */
        private String password;

        /**
         * The new user's email address.
         */
        private String email;

        /**
         * Sets the user to copy.
         *
         * @param userId the id of the user to copy
         * @return the builder instance
         */
        public Builder userId(String userId) {
            this.userId = userId;
            return this;
        }

        /**
         * Sets the new user's id.
         *
         * @param newUserId the new user's id; refused if another user already holds it
         * @return the builder instance
         */
        public Builder newUserId(String newUserId) {
            this.newUserId = newUserId;
            return this;
        }

        /**
         * Sets the new user's password.
         *
         * @param password the new user's password
         * @return the builder instance
         */
        public Builder password(String password) {
            this.password = password;
            return this;
        }

        /**
         * Sets the new user's email address.
         *
         * @param email the new user's email address; refused if another user already holds it
         * @return the builder instance
         */
        public Builder email(String email) {
            this.email = email;
            return this;
        }

        /**
         * Builds and returns a new instance of CopyUserRequest using the properties set on the Builder.
         *
         * @return a new CopyUserRequest instance.
         */
        public CopyUserRequest build() {
            return new CopyUserRequest(userId, newUserId, password, email);
        }
    }
}
