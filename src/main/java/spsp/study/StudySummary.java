package spsp.study;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import spsp.planning.ApproachNames;

/**
 * The study summary of one run: the factors, each base's record status, the
 * run's shortest realised values, every competitor judged, the three-factor front and the run
 * against the oracle. One {@value RecordsStore#STUDY_SUMMARY} per run folder, written from that
 * run's records alone. Values that are not known are NaN in Java and null in the JSON; maps keep
 * their order.
 *
 * <p>A competitor is one base guess at one calibration rung, named {@code <base>-<rung>} ({@link
 * #competitorName}). The extras ({@link #EXTRAS}) are judged the same way by the analysis but are
 * not part of the summary.
 *
 * @param schema the study-summary schema it was written with ({@link #SCHEMA} for new ones)
 * @param benchmark the benchmark instance
 * @param run the run number
 * @param seedRun the run seed
 * @param nEvals the evaluations the run's records requested
 * @param objectives the objectives, in the order of every pair ({@link RunRecord#OBJECTIVES})
 * @param quantileMethod how the factors' quantiles were computed ({@link #QUANTILE_METHOD})
 * @param factors base to rung to factor
 * @param bases each base with a record: its approach, status, reason and front size
 * @param skipped each base with no record in the run, and why
 * @param shortestRealised the shortest realised cost and duration over every ok base's plans
 * @param competitors every competitor of a base with a record, by name
 * @param front the three-factor front: the competitors no other one matches or beats
 * @param oracle the run against its ceiling
 * @param createdAt when it was written, ISO 8601 with offset, to the second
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

  /**
   * The study-summary schema. 2: the mean rung as a ratio of sums, and each competitor's gap; 3:
   * the oracle section; 4: the oracle's promise_against_ceiling; 5: the gaps against the matched
   * constant; 6: the study's base and approach names.
   */
  public static final int SCHEMA = 6;

  /** The factors' quantiles: linear interpolation (Hyndman and Fan type 7). */
  public static final String QUANTILE_METHOD = "linear";

  /** Base guess to the approach whose records hold its plans at factor 1, in the study's order. */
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
   * The extras, judged like the competitors but kept out of the comparisons: the regression's plans
   * at factor 1, and the probabilistic approach with its own P90 promises.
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

  /** A (cost, duration) pair. */
  public record Pair(double cost, double duration) {}

  /** A base's record in the run: its approach, status, reason (null when ok) and front size. */
  public record BaseStatus(String approach, String status, String reason, int frontSize) {}

  /**
   * One competitor in the run. A competitor of a failed base has that base's status and reason and
   * NaN values; the gaps are NaN without a judged constant.
   *
   * @param met the share of its plans whose realised cost and duration are both at most the promise
   * @param promisedCost median promised cost over the run's shortest realised cost
   * @param promisedDuration median promised duration over the run's shortest realised duration
   * @param realisedOverPromisedDuration median over plans of realised over promised duration
   * @param matchedFactor the factor of the matched constant
   * @param gap the met-share gap against the matched constant
   * @param costGap the promised-cost gap against the matched constant
   * @param onFront whether it is on the run's three-factor front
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

  /**
   * The run against the oracle, its ceiling. Without an ok oracle record with a front, {@code
   * skipped} says why and the regrets and promises are empty.
   *
   * @param approach the oracle's approach name
   * @param status the oracle record's status, null when the run has none
   * @param reason why the oracle record failed, null otherwise
   * @param skipped why the comparison was skipped, null when it was made
   * @param shortestRealised the oracle's lowest cost and shortest duration, null when skipped
   * @param regret per ok base, its regret
   * @param promiseAgainstCeiling per judged competitor, its median promised duration over the
   *     oracle's shortest duration
   */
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
