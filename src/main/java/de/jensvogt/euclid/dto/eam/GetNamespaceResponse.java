package de.jensvogt.euclid.dto.eam;

import de.jensvogt.euclid.dto.eam.model.Namespace;

/**
 * One namespace, as a listing describes each of its own.
 * <p>
 * The same {@link Namespace} a {@code listNamespaces} answer carries, rather than a shape of its
 * own, so that what a listing shows and what this shows cannot drift apart.
 *
 * @param namespace the namespace
 */
public record GetNamespaceResponse(Namespace namespace) {

    /**
     * Creates a new instance of the Builder for constructing a GetNamespaceResponse object.
     *
     * @return a new Builder instance for constructing GetNamespaceResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link GetNamespaceResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The namespace.
         */
        private Namespace namespace;

        /**
         * Sets the namespace.
         *
         * @param namespace the namespace
         * @return the builder instance
         */
        public Builder namespace(Namespace namespace) {
            this.namespace = namespace;
            return this;
        }

        /**
         * Builds and returns a new instance of GetNamespaceResponse using the properties set on the Builder.
         *
         * @return a new GetNamespaceResponse instance.
         */
        public GetNamespaceResponse build() {
            return new GetNamespaceResponse(namespace);
        }
    }
}
