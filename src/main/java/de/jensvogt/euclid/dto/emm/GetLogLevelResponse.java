package de.jensvogt.euclid.dto.emm;

/**
 * Response to get-log-level: the level a module's own output is logged at by the manager.
 *
 * @param name           the module, lower-cased if it was found only that way
 * @param logLevel       what set-log-level recorded, empty when nothing is
 * @param effectiveLevel the level in force - the recorded one, or without it the one
 *                       {@code euclid.logging.channels} gives the channel
 * @param source         where the effective level comes from: {@code "set-log-level"} or
 *                       {@code "configuration"}
 * @param channel        the manager's log channel the level applies to, {@code "module.<name>"}
 */
public record GetLogLevelResponse(String name, String logLevel, String effectiveLevel, String source,
                                  String channel) {
}
