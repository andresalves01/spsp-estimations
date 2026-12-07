package spsp.study;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The hypervolume ratio of each approach's realised front within one run.
 * Fronts are P x 2 arrays of (cost, duration), both minimised.
 *
 * <p>The reference front is the non-dominated union of the run's fronts. Each objective is
 * normalised to [0, 1] by the run's lowest and highest realised values (an objective on which
 * every plan has the same value normalises to 0), and the reference point is 1 + {@link
 * #REFERENCE_MARGIN} on both normalised objectives, so every realised plan strictly dominates it.
 * A front's ratio is its hypervolume over the reference front's.
 *
 * @param ratio approach to its ratio, in the order given (fronts, then measured ones)
 * @param excluded the approaches with an empty front (failed runs), left out of the reference
 *     front and of {@code ratio}
 */
public record Hypervolume(Map<String, Double> ratio, List<String> excluded) {

  /**
   * How far beyond the run's worst realised values the reference point lies, as a share of each
   * objective's range: r = 1 + 1/H on the normalised objectives, with H = mu - 1 for two
   * objectives and mu = 100 solutions (the NSGA-II population, the largest possible front), as
   * recommended by Ishibuchi et al. (2018), "How to specify a reference point in hypervolume
   * calculation for fair performance comparison", Evolutionary Computation 26(3).
   */
  public static final double REFERENCE_MARGIN = 1 / 99.0;

  public Hypervolume {
    ratio = Collections.unmodifiableMap(new LinkedHashMap<>(ratio));
    excluded = List.copyOf(excluded);
  }

  /** The ratios of the run's fronts, approach to P x 2 realised (cost, duration). */
  public static Hypervolume of(final Map<String, double[][]> fronts) {
    return of(fronts, Map.of());
  }

  /**
   * The ratios of the run's fronts, plus those of {@code measured} fronts against the same
   * reference (normalisation, reference point and union) without being part of it: such a ratio
   * can exceed 1, and plans beyond the reference point add nothing.
   */
  public static Hypervolume of(
      final Map<String, double[][]> fronts, final Map<String, double[][]> measured) {
    final Map<String, double[][]> every = new LinkedHashMap<>(fronts);
    every.putAll(measured);
    final List<String> excluded = new ArrayList<>();
    every.forEach(
        (name, front) -> {
          if (front.length == 0) {
            excluded.add(name);
          }
        });
    final List<double[]> points = new ArrayList<>();
    fronts.values().forEach(front -> points.addAll(Arrays.asList(front)));
    if (points.isEmpty()) {
      return new Hypervolume(Map.of(), excluded);
    }
    final double[] lower = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
    final double[] upper = {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
    for (final double[] point : points) {
      for (int k = 0; k < 2; k++) {
        lower[k] = Math.min(lower[k], point[k]);
        upper[k] = Math.max(upper[k], point[k]);
      }
    }
    final double[] span = new double[2];
    for (int k = 0; k < 2; k++) {
      span[k] = upper[k] > lower[k] ? upper[k] - lower[k] : 1.0;
    }
    final double unionVolume = volume(points, lower, span);
    final Map<String, Double> ratio = new LinkedHashMap<>();
    every.forEach(
        (name, front) -> {
          if (front.length > 0) {
            ratio.put(name, volume(Arrays.asList(front), lower, span) / unionVolume);
          }
        });
    return new Hypervolume(ratio, excluded);
  }

  /**
   * The hypervolume of the normalised points against the reference point: a sweep in increasing
   * cost over the points that strictly dominate it. Dominated points add nothing, so the union's
   * volume needs no non-dominated sorting first.
   */
  private static double volume(
      final List<double[]> points, final double[] lower, final double[] span) {
    final double reference = 1 + REFERENCE_MARGIN;
    final List<double[]> normalised = new ArrayList<>();
    for (final double[] point : points) {
      final double cost = (point[0] - lower[0]) / span[0];
      final double duration = (point[1] - lower[1]) / span[1];
      if (cost < reference && duration < reference) {
        normalised.add(new double[] {cost, duration});
      }
    }
    normalised.sort(
        Comparator.<double[]>comparingDouble(p -> p[0]).thenComparingDouble(p -> p[1]));
    double volume = 0;
    double ceiling = reference;
    for (final double[] point : normalised) {
      if (point[1] < ceiling) {
        volume += (reference - point[0]) * (ceiling - point[1]);
        ceiling = point[1];
      }
    }
    return volume;
  }
}
