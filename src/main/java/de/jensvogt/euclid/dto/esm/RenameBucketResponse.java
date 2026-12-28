package de.jensvogt.euclid.dto.esm;

/**
 * Response returned after a bucket has been renamed.
 *
 * <p>A rename changes the bucket's ERN as well as its name, so {@code ern} is the value later calls
 * have to use - the old one no longer answers to anything.
 *
 * @param name          the bucket's new name
 * @param ern           the bucket's new ERN (Entity Resource Name)
 * @param objects       the number of objects repointed at the new ERN
 * @param subscriptions the number of subscriptions repointed at the new ERN: the bucket's own, and
 *                      those of topics whose messages are stored in it
 * @param applications  the number of applications whose artifact bucket or resource list named the
 *                      bucket, repointed; 0 from a server that does not report it
 * @param grants        the number of grants whose resources named the bucket or objects in it,
 *                      repointed; 0 from a server that does not report it
 * @param routes        the number of API gateway upload routes that wrote into the bucket,
 *                      repointed; 0 from a server that does not report it
 */
public record RenameBucketResponse(String name, String ern, long objects, long subscriptions, long applications,
                                   long grants, long routes) {

    /**
     * Creates a response without the application, grant and route counts, which read as 0.
     *
     * @param name          see the record component of the same name
     * @param ern           see the record component of the same name
     * @param objects       see the record component of the same name
     * @param subscriptions see the record component of the same name
     */
    public RenameBucketResponse(String name, String ern, long objects, long subscriptions) {
        this(name, ern, objects, subscriptions, 0, 0, 0);
    }

    /**
     * Creates a new instance of the Builder for constructing a RenameBucketResponse object.
     *
     * @return a new Builder instance for constructing RenameBucketResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link RenameBucketResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The bucket's new name.
         */
        private String name;

        /**
         * The bucket's new ERN (Entity Resource Name).
         */
        private String ern;

        /**
         * The number of objects repointed at the new ERN.
         */
        private long objects;

        /**
         * The number of subscriptions repointed at the new ERN.
         */
        private long subscriptions;

        /**
         * The number of applications repointed at the new ERN.
         */
        private long applications;

        /**
         * The number of grants repointed at the new ERN.
         */
        private long grants;

        /**
         * The number of API gateway upload routes repointed at the new ERN.
         */
        private long routes;

        /**
         * Sets the bucket's new name.
         *
         * @param name the new bucket name
         * @return the builder instance
         */
        public Builder name(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the bucket's new ERN.
         *
         * @param ern the new bucket ERN
         * @return the builder instance
         */
        public Builder ern(String ern) {
            this.ern = ern;
            return this;
        }

        /**
         * Sets the number of objects repointed at the new ERN.
         *
         * @param objects the number of repointed objects
         * @return the builder instance
         */
        public Builder objects(long objects) {
            this.objects = objects;
            return this;
        }

        /**
         * Sets the number of subscriptions repointed at the new ERN.
         *
         * @param subscriptions the number of repointed subscriptions
         * @return the builder instance
         */
        public Builder subscriptions(long subscriptions) {
            this.subscriptions = subscriptions;
            return this;
        }

        /**
         * Sets the number of applications repointed at the new ERN.
         *
         * @param applications the number of repointed applications
         * @return the builder instance
         */
        public Builder applications(long applications) {
            this.applications = applications;
            return this;
        }

        /**
         * Sets the number of grants repointed at the new ERN.
         *
         * @param grants the number of repointed grants
         * @return the builder instance
         */
        public Builder grants(long grants) {
            this.grants = grants;
            return this;
        }

        /**
         * Sets the number of API gateway upload routes repointed at the new ERN.
         *
         * @param routes the number of repointed routes
         * @return the builder instance
         */
        public Builder routes(long routes) {
            this.routes = routes;
            return this;
        }

        /**
         * Builds and returns a new instance of RenameBucketResponse using the properties set on the Builder.
         *
         * @return a new RenameBucketResponse instance.
         */
        public RenameBucketResponse build() {
            return new RenameBucketResponse(name, ern, objects, subscriptions, applications, grants, routes);
        }
    }
}
