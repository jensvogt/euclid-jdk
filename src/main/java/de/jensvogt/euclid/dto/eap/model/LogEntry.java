package de.jensvogt.euclid.dto.eap.model;

import java.util.List;
import java.util.Locale;

/**
 * One line of an application instance's output, as the gateway's log relay delivers it.
 *
 * <p>Every level arrives, whatever the application's log channel lets through to the log files:
 * the relay records a line at its own level before the channel's level is applied, so turning an
 * application's logging down with {@link de.jensvogt.euclid.module.eap.EuclidEap#setLogLevel} does
 * not hide anything from a viewer. A caller that wants less filters with {@link #atLeast(String)}.
 *
 * @param timestamp when the line was written: the application's own timestamp when it logged JSON
 *                  that carried one, otherwise when euclid read the line. ISO8601, UTC,
 *                  milliseconds
 * @param level     {@code trace}, {@code debug}, {@code info}, {@code warning}, {@code error} or
 *                  {@code fatal}; a line that said nothing about its own level is given one by the
 *                  server. Empty only for a line relayed by a worker too old to send one
 * @param stream    {@code "stdout"} or {@code "stderr"} - which pipe the line came out of
 * @param message   the line, sanitised by the server; for a JSON record, its message
 */
public record LogEntry(String timestamp, String level, String stream, String message) {

    /**
     * The levels from least to most severe, in the order the server's names rank them.
     */
    private static final List<String> LEVELS = List.of("trace", "debug", "info", "warning", "error", "fatal");

    /**
     * Whether this line is at least as severe as {@code minimum}.
     *
     * <p>Done here rather than asked of the server because the relay has no level parameter: it
     * sends every line so that one subscription serves every viewer, whatever each wants to see.
     * A line whose level this client does not know is kept rather than dropped - hiding output
     * nobody can classify is the worse mistake for a log viewer.
     *
     * @param minimum the least severe level to keep, e.g. {@code "warning"}; case is ignored, and
     *                {@code null}, empty or an unknown name keeps everything
     * @return {@code true} if the line should be shown at that minimum
     */
    public boolean atLeast(String minimum) {
        int wanted = minimum == null ? -1 : LEVELS.indexOf(minimum.toLowerCase(Locale.ROOT));
        int actual = level == null ? -1 : LEVELS.indexOf(level.toLowerCase(Locale.ROOT));
        return wanted < 0 || actual < 0 || actual >= wanted;
    }
}
