package spsp.sanity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * Non-dominated sets and attainment surfaces of (cost, duration) points, both minimised, as the
 * sanity check draws them (Knowles 2005, cited by Chicano et al. 2011 as [11]).
 */
public final class Attainment {

  private static final Comparator<double[]> BY_COST_THEN_DURATION =
      Comparator.<double[]>comparingDouble(point -> point[0])
          .thenComparingDouble(point -> point[1]);

  /** The non-dominated points, distinct and sorted by cost. */
  public static double[][] nonDominated(final List<double[]> points) {
    final double[][] sorted =
        points.stream().sorted(BY_COST_THEN_DURATION).toArray(double[][]::new);
    final List<double[]> kept = new ArrayList<>();
    double bestDuration = Double.POSITIVE_INFINITY;
    for (final double[] point : sorted) {
      if (point[1] < bestDuration) {
        kept.add(new double[] {point[0], point[1]});
        bestDuration = point[1];
      }
    }
    return kept.toArray(double[][]::new);
  }

  /** The non-dominated points of one run's front. */
  public static double[][] nonDominated(final double[][] points) {
    return nonDominated(Arrays.asList(points));
  }

  /**
   * The level-attainment surface of several runs (Knowles 2005), as the corners of a 2-D
   * staircase, sorted by cost.
   *
   * <p>A point is attained by a run when one of the run's points weakly dominates it; the surface
   * bounds the points attained by at least ceil(level x runs) runs. Runs with no feasible plan
   * attain nothing.
   *
   * @param fronts one (cost, duration) array per run, empty for a run with no feasible plan
   */
  public static double[][] surface(final List<double[][]> fronts, final double level) {
    final int needed = (int) Math.ceil(level * fronts.size());
    final List<double[][]> runs = fronts.stream().map(Attainment::nonDominated).toList();
    final TreeSet<Double> costs = new TreeSet<>();
    runs.forEach(run -> Arrays.stream(run).forEach(point -> costs.add(point[0])));
    final List<double[]> corners = new ArrayList<>();
    for (final double cost : costs) {
      final double[] best = new double[runs.size()];
      for (int r = 0; r < runs.size(); r++) {
        best[r] = Double.POSITIVE_INFINITY;
        for (final double[] point : runs.get(r)) {
          if (point[0] <= cost) {
            best[r] = Math.min(best[r], point[1]);
          }
        }
      }
      Arrays.sort(best);
      // the needed-th shortest duration; with needed = 0, the longest
      final double duration = best[needed == 0 ? best.length - 1 : needed - 1];
      if (Double.isFinite(duration)
          && (corners.isEmpty() || duration < corners.get(corners.size() - 1)[1])) {
        corners.add(new double[] {cost, duration});
      }
    }
    return corners.toArray(double[][]::new);
  }

  private Attainment() {}
}
