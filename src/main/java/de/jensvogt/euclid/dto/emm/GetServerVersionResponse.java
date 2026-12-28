package de.jensvogt.euclid.dto.emm;

/**
 * Response to get-server-version.
 *
 * @param version the version of the euclid-mgr the endpoint is served by. That is the manager's
 *                own version, which after a package upgrade that has not restarted it can differ
 *                from what is installed
 */
public record GetServerVersionResponse(String version) {
}
