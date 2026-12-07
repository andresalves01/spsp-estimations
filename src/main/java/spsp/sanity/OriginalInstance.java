package spsp.sanity;

import spsp.data.Benchmark;
import spsp.instance.Instance;
import spsp.planning.PlanningInputs;

/**
 * An instance as Chicano et al. (2011) solve it: Málaga's salaries and synthetic efforts (person-
 * months), with no issues. Durations come out in months.
 */
public record OriginalInstance(Instance instance, PlanningInputs planning) {

  /** The original instance of the benchmark. */
  public static OriginalInstance of(final Benchmark benchmark) {
    return new OriginalInstance(
        Instance.of(benchmark), PlanningInputs.deterministic(benchmark.efforts()));
  }
}
