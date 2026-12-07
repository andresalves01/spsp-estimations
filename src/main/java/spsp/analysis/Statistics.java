package spsp.analysis;

import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.IntStream;
import org.apache.commons.math3.special.Erf;
import spsp.study.Calibration;

/**
 * The study's statistics: the two-sided Wilcoxon signed-rank test with zero differences dropped
 * (Wilcoxon 1945), Holm's step-down correction (Holm 1979), Vargha and Delaney's A12 and linear
 * quantiles (Hyndman and Fan type 7). NaN stands for "no value" throughout.
 */
public final class Statistics {

  /**
   * Below 6 differing pairs no two-sided signed-rank p-value can reach 0.05 (2 / 2^5 = 0.0625): the
   * study reports no test.
   */
  public static final int MIN_PAIRS = 6;

  /** Above this many differences (zeros included) the test uses the normal approximation. */
  private static final int EXACT_LIMIT = 50;

  /** Up to this many differences, with ties or zeros, the test is an exact permutation test. */
  private static final int PERMUTATION_LIMIT = 13;

  /** The relative tolerance when comparing a permutation's statistic with the observed one. */
  private static final double PERMUTATION_TOLERANCE = 1e-14;

  private Statistics() {}

  /**
   * A signed-rank test: the statistic min(R+, R-), the two-sided p and the differing pairs, the
   * only ones the test uses. Statistic and p are NaN when there was no test.
   */
  public record SignedRank(double statistic, double p, int differing) {}

  /**
   * The study's signed-rank test of paired values ({@code baseline - other}): zero differences are
   * dropped, and with fewer than {@link #MIN_PAIRS} differing pairs (none at all included) there is
   * no test.
   */
  public static SignedRank signedRank(final double[] baseline, final double[] other) {
    if (baseline.length != other.length) {
      throw new IllegalArgumentException("paired values need the same length");
    }
    final double[] differences = new double[baseline.length];
    for (int i = 0; i < differences.length; i++) {
      differences[i] = baseline[i] - other[i];
    }
    final int differing = nonZero(differences).length;
    if (differing < MIN_PAIRS) {
      return new SignedRank(Double.NaN, Double.NaN, differing);
    }
    return wilcoxon(differences);
  }

  /**
   * The two-sided Wilcoxon signed-rank test of the differences, zeros dropped, with the method
   * chosen by size: the normal approximation above 50 differences; else the exact
   * distribution when there are no ties and no zeros; else, up to 13 differences, the exact
   * permutation test over every sign flip; else the normal approximation with the tie correction
   * (no continuity correction).
   */
  static SignedRank wilcoxon(final double[] differences) {
    final double[] kept = nonZero(differences);
    final int m = kept.length;
    final double[] ranks = ranks(abs(kept));
    double plus = 0;
    double minus = 0;
    for (int i = 0; i < m; i++) {
      if (kept[i] > 0) {
        plus += ranks[i];
      } else {
        minus += ranks[i];
      }
    }
    final double statistic = Math.min(plus, minus);
    final int n = differences.length;
    final boolean zeros = m < n;
    final boolean ties = tieCorrection(abs(kept)) > 0;
    final double p;
    if (n > EXACT_LIMIT) {
      p = normal(plus, m, abs(kept));
    } else if (!ties && !zeros) {
      p = exact(plus, m);
    } else if (n <= PERMUTATION_LIMIT) {
      p = permutation(plus, ranks);
    } else {
      p = normal(plus, m, abs(kept));
    }
    return new SignedRank(statistic, p, m);
  }

  private static double exact(final double plus, final int m) {
    // counts[k]: the sign assignments of ranks 1..m whose positive ranks sum to k
    final int total = m * (m + 1) / 2;
    final long[] counts = new long[total + 1];
    counts[0] = 1;
    for (int rank = 1; rank <= m; rank++) {
      for (int k = total; k >= rank; k--) {
        counts[k] += counts[k - rank];
      }
    }
    final double all = Math.pow(2, m);
    final int observed = (int) Math.round(plus);
    long atMost = 0;
    long atLeast = 0;
    for (int k = 0; k <= total; k++) {
      if (k <= observed) {
        atMost += counts[k];
      }
      if (k >= observed) {
        atLeast += counts[k];
      }
    }
    return Math.min(1.0, 2 * Math.min(atMost / all, atLeast / all));
  }

  private static double permutation(final double plus, final double[] ranks) {
    final int m = ranks.length;
    final double gamma = Math.abs(PERMUTATION_TOLERANCE * plus);
    final int flips = 1 << m;
    long less = 0;
    long greater = 0;
    for (int signs = 0; signs < flips; signs++) {
      double sum = 0;
      for (int i = 0; i < m; i++) {
        if ((signs & (1 << i)) != 0) {
          sum += ranks[i];
        }
      }
      if (sum <= plus + gamma) {
        less++;
      }
      if (sum >= plus - gamma) {
        greater++;
      }
    }
    return Math.min(1.0, 2 * Math.min(less / (double) flips, greater / (double) flips));
  }

  private static double normal(final double plus, final int m, final double[] magnitudes) {
    final double mean = m * (m + 1.0) * 0.25;
    double variance = m * (m + 1.0) * (2.0 * m + 1.0);
    variance -= tieCorrection(magnitudes) / 2;
    final double z = (plus - mean) / Math.sqrt(variance / 24);
    // 2 min(cdf(z), sf(z)) of the standard normal
    return Math.min(1.0, Erf.erfc(Math.abs(z) / Math.sqrt(2)));
  }

  /** The sum of t^3 - t over the groups of t equal values. */
  private static double tieCorrection(final double[] values) {
    final double[] sorted = values.clone();
    Arrays.sort(sorted);
    double correction = 0;
    int start = 0;
    while (start < sorted.length) {
      int end = start;
      while (end + 1 < sorted.length && sorted[end + 1] == sorted[start]) {
        end++;
      }
      final double t = end - start + 1.0;
      correction += t * t * t - t;
      start = end + 1;
    }
    return correction;
  }

  /** The ranks of the values, 1-based, ties given their average rank ({@code rankdata}). */
  static double[] ranks(final double[] values) {
    final Integer[] order =
        IntStream.range(0, values.length).boxed().toArray(Integer[]::new);
    Arrays.sort(order, Comparator.comparingDouble(i -> values[i]));
    final double[] ranks = new double[values.length];
    int start = 0;
    while (start < order.length) {
      int end = start;
      while (end + 1 < order.length && values[order[end + 1]] == values[order[start]]) {
        end++;
      }
      final double average = (start + end) / 2.0 + 1;
      for (int k = start; k <= end; k++) {
        ranks[order[k]] = average;
      }
      start = end + 1;
    }
    return ranks;
  }

  /**
   * W+ - W-, the signed-rank sum of the non-zero values: above 0 they lie mostly above 0, the
   * direction of a one-sample test against 0.
   */
  public static double direction(final double[] values) {
    final double[] kept = nonZero(values);
    final double[] ranks = ranks(abs(kept));
    double sum = 0;
    for (int i = 0; i < kept.length; i++) {
      sum += Math.signum(kept[i]) * ranks[i];
    }
    return sum;
  }

  /**
   * Holm's step-down adjusted p-values. NaN p-values stay NaN and are not counted among the
   * comparisons.
   */
  public static double[] holm(final double[] pValues) {
    final double[] adjusted = new double[pValues.length];
    Arrays.fill(adjusted, Double.NaN);
    final Integer[] tested =
        IntStream.range(0, pValues.length)
            .filter(i -> !Double.isNaN(pValues[i]))
            .boxed()
            .toArray(Integer[]::new);
    Arrays.sort(tested, Comparator.comparingDouble(i -> pValues[i]));
    double running = 0;
    for (int k = 0; k < tested.length; k++) {
      running = Math.max(running, Math.min(1.0, (tested.length - k) * pValues[tested[k]]));
      adjusted[tested[k]] = running;
    }
    return adjusted;
  }

  /**
   * Vargha and Delaney's A12 over every pair of values: P(baseline better than other) + P(equal) /
   * 2. Above 0.5 the baseline tends to be better.
   */
  public static double a12(
      final double[] baseline, final double[] other, final boolean lowerIsBetter) {
    final double sign = lowerIsBetter ? -1 : 1;
    long greater = 0;
    long equal = 0;
    for (final double b : baseline) {
      for (final double o : other) {
        if (sign * b > sign * o) {
          greater++;
        } else if (b == o) {
          equal++;
        }
      }
    }
    final double pairs = (double) baseline.length * other.length;
    return greater / pairs + (equal / pairs) / 2;
  }

  /**
   * The quantile by linear interpolation between the order statistics at (n - 1) q
   * (Hyndman and Fan type 7). NaN when any value is NaN or there are none.
   */
  public static double quantile(final double[] values, final double q) {
    if (Arrays.stream(values).anyMatch(Double::isNaN)) {
      return Double.NaN;
    }
    return Calibration.linearQuantile(values, q);
  }

  /** The median of the values that are not NaN; NaN when there are none. */
  public static double median(final double[] values) {
    final double[] kept = Arrays.stream(values).filter(v -> !Double.isNaN(v)).sorted().toArray();
    if (kept.length == 0) {
      return Double.NaN;
    }
    final int middle = kept.length / 2;
    return kept.length % 2 == 1 ? kept[middle] : (kept[middle - 1] + kept[middle]) / 2;
  }

  /** The mean of the values that are not NaN; NaN when there are none. */
  public static double mean(final double[] values) {
    return Arrays.stream(values).filter(v -> !Double.isNaN(v)).average().orElse(Double.NaN);
  }

  private static double[] nonZero(final double[] values) {
    return Arrays.stream(values).filter(v -> v != 0).toArray();
  }

  private static double[] abs(final double[] values) {
    return Arrays.stream(values).map(Math::abs).toArray();
  }
}
