package de.jensvogt.euclid.dto.eag;

import java.util.List;

/**
 * One route's source allow-list - what list-allowed-sources, add-allowed-source and
 * remove-allowed-source answer with.
 *
 * <p>An empty list is a route open to every address, not one closed to all of them;
 * {@link #restricted()} says which, so nobody has to read {@code []} as "nobody".
 *
 * @param routeId        the route
 * @param allowedSources the client addresses and CIDR ranges the route accepts requests from, in
 *                       the canonical form they are stored in (a single address as {@code /32} or
 *                       {@code /128})
 * @param count          how many entries there are, which is {@code allowedSources.size()}
 * @param restricted     whether the route accepts requests only from those entries; {@code false}
 *                       when the list is empty and every address may call it
 * @param added          add-allowed-source only: the entries that were not listed before. One
 *                       already listed is no error and is left out here; empty on every other
 *                       action
 * @param removed        remove-allowed-source only: the entries removed; empty on every other action
 */
public record AllowedSourcesResponse(String routeId, List<String> allowedSources, long count, boolean restricted,
                                     List<String> added, List<String> removed) {

    /**
     * Creates a new instance of the Builder for constructing an AllowedSourcesResponse object.
     *
     * @return a new Builder instance for constructing AllowedSourcesResponse.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link AllowedSourcesResponse} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The route.
         */
        private String routeId;

        /**
         * The route's allowed sources.
         */
        private List<String> allowedSources = List.of();

        /**
         * How many entries there are.
         */
        private long count;

        /**
         * Whether the route accepts requests only from the listed entries.
         */
        private boolean restricted;

        /**
         * The entries add-allowed-source added.
         */
        private List<String> added = List.of();

        /**
         * The entries remove-allowed-source removed.
         */
        private List<String> removed = List.of();

        /**
         * Sets the route.
         *
         * @param routeId the route ID
         * @return the builder instance
         */
        public Builder routeId(String routeId) {
            this.routeId = routeId;
            return this;
        }

        /**
         * Sets the route's allowed sources.
         *
         * @param allowedSources the addresses and networks, canonical
         * @return the builder instance
         */
        public Builder allowedSources(List<String> allowedSources) {
            this.allowedSources = allowedSources;
            return this;
        }

        /**
         * Sets how many entries there are.
         *
         * @param count the number of entries
         * @return the builder instance
         */
        public Builder count(long count) {
            this.count = count;
            return this;
        }

        /**
         * Sets whether the route accepts requests only from the listed entries.
         *
         * @param restricted {@code false} for a route open to every address
         * @return the builder instance
         */
        public Builder restricted(boolean restricted) {
            this.restricted = restricted;
            return this;
        }

        /**
         * Sets the entries add-allowed-source added.
         *
         * @param added the entries that were new
         * @return the builder instance
         */
        public Builder added(List<String> added) {
            this.added = added;
            return this;
        }

        /**
         * Sets the entries remove-allowed-source removed.
         *
         * @param removed the entries removed
         * @return the builder instance
         */
        public Builder removed(List<String> removed) {
            this.removed = removed;
            return this;
        }

        /**
         * Builds and returns a new instance of AllowedSourcesResponse using the properties set on the Builder.
         *
         * @return a new AllowedSourcesResponse instance.
         */
        public AllowedSourcesResponse build() {
            return new AllowedSourcesResponse(routeId, allowedSources, count, restricted, added, removed);
        }
    }
}
