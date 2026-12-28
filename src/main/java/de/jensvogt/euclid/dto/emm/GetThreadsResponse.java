package de.jensvogt.euclid.dto.emm;

/**
 * Response to get-threads: the number of worker threads each of a module's processes runs.
 * <p>
 * One number rather than a range: a module runs a fixed pool of threads, and only its instances
 * are scaled.
 *
 * @param name             the module
 * @param threads          the thread count set-threads recorded, or without one
 *                         {@code euclid.modules.<module>.threads}; {@code null} when neither says
 *                         anything and the module uses a default compiled into it, which is not
 *                         known outside it
 * @param source           where the count comes from: {@code "set-threads"},
 *                         {@code "configuration"} or {@code "module default"}
 * @param runningInstances how many instances run now - instances started before the last
 *                         set-threads still run the old count until the manager has cycled them
 */
public record GetThreadsResponse(String name, Long threads, String source, long runningInstances) {
}
