package de.jensvogt.euclid.dto.eag;

import java.util.List;

/**
 * Request body for add-allowed-source and remove-allowed-source: the entries to add to, or remove
 * from, one route's source allow-list.
 *
 * <p>Entries may be written in any form the server can parse - {@code 192.168.1.7},
 * {@code 10.0.0.0/8}, {@code 2001:db8::/32} - and are compared in canonical form, so
 * {@code 192.168.1.7} removes {@code 192.168.1.7/32}. One that is not an address or network is
 * refused with 400 and nothing is applied.
 *
 * @param routeId the route to change. Required
 * @param sources the client addresses or CIDR ranges to add or remove; at least one
 * @param open    remove-allowed-source only: {@code true} to allow removing the last entry, which
 *                opens the route to every address again; {@code null} or {@code false} has that
 *                refused with 409. Never sent by add-allowed-source
 */
public record AllowedSourcesRequest(String routeId, List<String> sources, Boolean open) {

    /**
     * Creates a new instance of the Builder for constructing an AllowedSourcesRequest object.
     *
     * @return a new Builder instance for constructing AllowedSourcesRequest.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for constructing {@link AllowedSourcesRequest} instances.
     */
    public static final class Builder {

        /**
         * Creates an empty builder.
         */
        public Builder() {
        }

        /**
         * The route to change.
         */
        private String routeId;

        /**
         * The client addresses or CIDR ranges to add or remove.
         */
        private List<String> sources = List.of();

        /**
         * Whether removing the last entry may open the route; null to leave it out.
         */
        private Boolean open;

        /**
         * Sets the route to change.
         *
         * @param routeId the route ID
         * @return the builder instance
         */
        public Builder routeId(String routeId) {
            this.routeId = routeId;
            return this;
        }

        /**
         * Sets the client addresses or CIDR ranges to add or remove.
         *
         * @param sources addresses or networks, e.g. {@code List.of("10.0.0.0/8", "192.168.1.7")}
         * @return the builder instance
         */
        public Builder sources(List<String> sources) {
            this.sources = sources;
            return this;
        }

        /**
         * Allows a removal to take the last entry, opening the route to every address.
         *
         * @param open {@code true} to allow it
         * @return the builder instance
         */
        public Builder open(boolean open) {
            this.open = open ? Boolean.TRUE : null;
            return this;
        }

        /**
         * Builds and returns a new instance of AllowedSourcesRequest using the properties set on the Builder.
         *
         * @return a new AllowedSourcesRequest instance.
         */
        public AllowedSourcesRequest build() {
            return new AllowedSourcesRequest(routeId, sources, open);
        }
    }
}
