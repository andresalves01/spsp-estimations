package spsp.sanity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import spsp.data.Benchmark;

/**
 * The runs of the sanity check on one original instance.
 *
 * @param benchmark the benchmark instance
 * @param fronts one (cost, duration) array per run, empty for a run with no feasible plan
 * @param evaluations the NSGA-II budget of each run
 */
public record SanityResult(Benchmark benchmark, List<double[][]> fronts, int evaluations) {

  /** The 50% attainment surface of the runs. */
  public static final double LEVEL = 0.5;

  /** The runs that ended with no feasible plan. */
  public int failures() {
    return (int) fronts.stream().filter(front -> front.length == 0).count();
  }

  /** The best front over all runs, the role of the paper's reference Pareto front. */
  public double[][] bestFront() {
    final List<double[]> points = new ArrayList<>();
    fronts.forEach(front -> points.addAll(Arrays.asList(front)));
    return Attainment.nonDominated(points);
  }

  /** The 50% attainment surface of the runs. */
  public double[][] attainment() {
    return Attainment.surface(fronts, LEVEL);
  }

  /**
   * The cost infimum with continuous dedications: every task done almost only by the cheapest
   * employee, the others holding a vanishing share only to cover skills.
   */
  public double continuousCostFloor() {
    return Arrays.stream(benchmark.efforts()).sum()
        * Arrays.stream(benchmark.salaries()).min().orElseThrow();
  }

  /** The instance's name in Chicano et al. (2011): iT-EgS (group 1) or iT-EpM (group 2). */
  public String paperName() {
    final String[] parts = benchmark.name().replaceFirst("^inst", "").split("-");
    if (parts.length == 3) {
      return "i" + parts[0] + "-" + parts[1] + "g" + parts[2];
    }
    return "i" + parts[0] + "-" + parts[1] + "p" + parts[3];
  }
}
