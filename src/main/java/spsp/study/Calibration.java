package spsp.study;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import spsp.data.Issue;
import spsp.data.TccData;
import spsp.planning.ApproachNames;

/**
 * The calibration ladder: each base guess's factors, learned from its
 * error factors r = observed / base guess on the training issues.
 *
 * <p>The mean rung is the ratio of sums, Σ observed / Σ base (Cochran 1977, ch. 6), which gets a
 * project's sums right on average for any base. P75, P80 and P90 are linear quantiles of r ({@link
 * #linearQuantile}). The constant base guesses the training median for every
 * issue, the analogy each issue's analogy and the regression each issue's TCC estimate.
 */
public final class Calibration {

  /** Rung to the quantile level of the error factors; the mean rung is not a quantile. */
  private static final Map<String, Double> QUANTILE_RUNGS =
      Map.of("p75", 0.75, "p80", 0.80, "p90", 0.90);

  private Calibration() {}

  /**
   * Base to rung to factor, both in the study's order ({@link StudySummary#BASES}, {@link
   * StudySummary#RUNGS}), from the training issues.
   */
  public static Map<String, Map<String, Double>> factors(final List<Issue> training) {
    final double[] observed = training.stream().mapToDouble(Issue::observed).toArray();
    final double median = TccData.median(observed);
    final Map<String, Map<String, Double>> factors = new LinkedHashMap<>();
    for (final String base : StudySummary.BASES.keySet()) {
      final double[] guess =
          training.stream().mapToDouble(issue -> guess(base, issue, median)).toArray();
      final double[] errorFactors = new double[observed.length];
      for (int i = 0; i < observed.length; i++) {
        errorFactors[i] = observed[i] / guess[i];
      }
      final Map<String, Double> rungs = new LinkedHashMap<>();
      for (final String rung : StudySummary.RUNGS) {
        rungs.put(
            rung,
            QUANTILE_RUNGS.containsKey(rung)
                ? linearQuantile(errorFactors, QUANTILE_RUNGS.get(rung))
                : sum(observed) / sum(guess));
      }
      factors.put(base, Collections.unmodifiableMap(rungs));
    }
    return Collections.unmodifiableMap(factors);
  }

  /**
   * The quantile at level {@code q} (0 to 1) of {@code values} with linear interpolation between
   * the order statistics at position (n - 1) q (Hyndman and Fan type 7), interpolating from the
   * nearer order statistic. NaN for no values.
   */
  public static double linearQuantile(final double[] values, final double q) {
    if (values.length == 0) {
      return Double.NaN;
    }
    final double[] sorted = values.clone();
    Arrays.sort(sorted);
    final double position = (sorted.length - 1) * q;
    if (position >= sorted.length - 1) {
      return sorted[sorted.length - 1];
    }
    final int below = (int) Math.floor(position);
    final double weight = position - below;
    final double a = sorted[below];
    final double b = sorted[below + 1];
    final double difference = b - a;
    // from the nearer end, so that a weight of 1 gives b exactly
    return weight >= 0.5 ? b - difference * (1 - weight) : a + difference * weight;
  }

  private static double guess(final String base, final Issue issue, final double median) {
    return switch (base) {
      case ApproachNames.CONSTANT -> median;
      case ApproachNames.ANALOGY -> issue.analogy();
      case ApproachNames.REGRESSION -> issue.estimate();
      default -> throw new IllegalArgumentException("not a base guess: " + base);
    };
  }

  private static double sum(final double[] values) {
    double total = 0;
    for (final double value : values) {
      total += value;
    }
    return total;
  }
}
