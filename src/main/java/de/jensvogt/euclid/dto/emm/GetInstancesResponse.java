package de.jensvogt.euclid.dto.emm;

/**
 * Response to get-instances: the instance limits the autoscaler works within for one module.
 * <p>
 * Each limit is the one set-instances recorded, or without one the module's configuration, which
 * its source says - the two can differ, since either limit can be set on its own.
 *
 * @param name               the module
 * @param minInstances       the floor kept running
 * @param maxInstances       the ceiling the pool may scale up to
 * @param minInstancesSource where the floor comes from: {@code "set-instances"} or
 *                           {@code "configuration"}
 * @param maxInstancesSource where the ceiling comes from: {@code "set-instances"} or
 *                           {@code "configuration"}
 * @param runningInstances   how many instances run now, which the manager keeps within the limits
 */
public record GetInstancesResponse(String name, long minInstances, long maxInstances, String minInstancesSource,
                                   String maxInstancesSource, long runningInstances) {
}
