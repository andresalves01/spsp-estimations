package spsp.sanity;

import spsp.data.Benchmark;
import spsp.instance.Instance;
import spsp.planning.PlanningInputs;

/**
 * A benchmark instance as Chicano et al. (2011) solve it: the benchmark's structure, Malaga's
 * salaries and Malaga's synthetic efforts (person-months) as deterministic plan efforts, with no
 * bound issues. Salaries are per month, so durations come out in months and costs in the units of
 * the paper's figures.
 *
 * @param instance the instance to optimise
 * @param planning the deterministic planning inputs that carry Malaga's efforts
 */
public record OriginalInstance(Instance instance, PlanningInputs planning) {

  /** The original instance of the benchmark. */
  public static OriginalInstance of(final Benchmark benchmark) {
    return new OriginalInstance(
        Instance.of(benchmark), PlanningInputs.deterministic(benchmark.efforts()));
  }
}
