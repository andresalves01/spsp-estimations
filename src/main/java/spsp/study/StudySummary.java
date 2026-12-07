package spsp.study;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import spsp.planning.ApproachNames;

/**
 * The judging of one run, stored as {@value RecordsStore#STUDY_SUMMARY} in its folder: the factors,
 * the status of each estimator's record, the run's shortest realised values, every competitor
 * judged, the three-factor front and the comparison with the oracle.
 *
 * <p>A competitor is an estimator at one calibration rung, named {@code <base>-<rung>}. Unknown
 * values are NaN in Java and null in the JSON.
 */
public record StudySummary(
    int schema,
    String benchmark,
    int run,
    long seedRun,
    int nEvals,
    List<String> objectives,
    String quantileMethod,
    Map<String, Map<String, Double>> factors,
    Map<String, BaseStatus> bases,
    Map<String, String> skipped,
    Pair shortestRealised,
    Map<String, Competitor> competitors,
    List<String> front,
    Oracle oracle,
    String createdAt) {

  /** The study-summary schema. */
  public static final int SCHEMA = 6;

  /** The factors' quantiles: linear interpolation (Hyndman and Fan type 7). */
  public static final String QUANTILE_METHOD = "linear";

  /** Estimator to the approach whose records hold its plans at factor 1. */
  public static final Map<String, String> BASES =
      ordered(
          ApproachNames.CONSTANT, ApproachNames.CONSTANT,
          ApproachNames.ANALOGY, ApproachNames.ANALOGY,
          ApproachNames.REGRESSION, ApproachNames.REGRESSION);

  /** The calibration rungs, in order: the mean (a ratio of sums) and three quantiles. */
  public static final List<String> RUNGS = List.of("mean", "p75", "p80", "p90");

  /** The twelve competitors, base by base and rung by rung. */
  public static final List<String> COMPETITORS =
      BASES.keySet().stream()
          .flatMap(base -> RUNGS.stream().map(rung -> competitorName(base, rung)))
          .toList();

  /**
   * The extras, kept out of the comparisons: the regression at factor 1 and the probabilistic
   * approach.
   */
  public static final List<String> EXTRAS =
      List.of(ApproachNames.REGRESSION + "-uncalibrated", ApproachNames.PROBABILISTIC);

  public StudySummary {
    objectives = List.copyOf(objectives);
    front = List.copyOf(front);
  }

  /** {@code <base>-<rung>}, for example {@code regression-p80}. */
  public static String competitorName(final String base, final String rung) {
    return base + "-" + rung;
  }

  public record Pair(double cost, double duration) {}

  /** A base's record in the run: its approach, status, reason (null when ok) and front size. */
  public record BaseStatus(String approach, String status, String reason, int frontSize) {}

  /**
   * One competitor in the run. Its values are NaN when its estimator failed, and its gaps are NaN
   * without a judged constant.
   */
  public record Competitor(
      String base,
      String rung,
      double factor,
      String status,
      String reason,
      double met,
      double promisedCost,
      double promisedDuration,
      double realisedOverPromisedDuration,
      double matchedFactor,
      double gap,
      double costGap,
      boolean onFront) {

    /** Whether it was judged: its base's record was ok with a front. */
    public boolean isJudged() {
      return !Double.isNaN(met);
    }
  }

  /** A base's regret against the oracle: cost and duration ratios, 1 - hypervolume ratio. */
  public record Regret(double cost, double duration, double hypervolume) {}

  /** The run against the oracle; {@code skipped} says why when there is no ok oracle front. */
  public record Oracle(
      String approach,
      String status,
      String reason,
      String skipped,
      Pair shortestRealised,
      Map<String, Regret> regret,
      Map<String, Double> promiseAgainstCeiling) {

    /** The section of a run whose oracle comparison was skipped, for {@code why}. */
    public static Oracle skipped(final String why) {
      return new Oracle(ApproachNames.ORACLE, null, null, why, null, Map.of(), Map.of());
    }
  }

  private static Map<String, String> ordered(final String... keysAndValues) {
    final Map<String, String> map = new LinkedHashMap<>();
    for (int i = 0; i < keysAndValues.length; i += 2) {
      map.put(keysAndValues[i], keysAndValues[i + 1]);
    }
    return Collections.unmodifiableMap(map);
  }
}
