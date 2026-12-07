package spsp.study;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import spsp.data.TccData;
import spsp.planning.ApproachNames;
import spsp.study.StudySummary.BaseStatus;
import spsp.study.StudySummary.Competitor;
import spsp.study.StudySummary.Pair;

/**
 * Judges one run from its stored records; nothing is optimised again.
 *
 * <p>A competitor is an estimator at one calibration rung. Since the schedule does not depend on
 * the factor, its promises are the stored plan values times the factor ({@link #promises}).
 */
public final class StudyJudging {

  /** Each extra's approach: the regression's plans, and the probabilistic approach. */
  private static final Map<String, String> EXTRA_APPROACHES =
      Map.of(
          StudySummary.EXTRAS.get(0), ApproachNames.REGRESSION,
          StudySummary.EXTRAS.get(1), ApproachNames.PROBABILISTIC);

  /**
   * Factor applied to an extra's plan values: 1 for the uncalibrated regression. The probabilistic
   * approach promises its own values.
   */
  private static final Map<String, Double> EXTRA_FACTORS =
      Map.of(StudySummary.EXTRAS.get(0), 1.0);

  private StudyJudging() {}

  /**
   * The study summary of one run, from its records and the calibration factors. An estimator with
   * no record is listed under {@code skipped}; the competitors of a failed one have no values.
   */
  public static StudySummary summarise(
      final Map<String, RunRecord> records, final Map<String, Map<String, Double>> factors) {
    final Map<String, RunRecord> baseRecords = new LinkedHashMap<>();
    records.forEach(
        (approach, record) -> {
          if (StudySummary.BASES.containsValue(approach)) {
            baseRecords.put(approach, record);
          }
        });
    final RunRecord first =
        (baseRecords.isEmpty() ? records : baseRecords).values().iterator().next();
    checkComparable(first, baseRecords, "schema", RunRecord::schema);
    checkComparable(first, baseRecords, "benchmark", RunRecord::benchmark);
    checkComparable(first, baseRecords, "run", RunRecord::run);
    checkComparable(first, baseRecords, "run seed", record -> record.seeds().run());
    checkComparable(
        first, baseRecords, "number of evaluations", record -> record.nEvals().requested());
    // a base that failed before building its instance has no source project to compare
    final Map<String, RunRecord> withInstance = new LinkedHashMap<>();
    baseRecords.forEach(
        (approach, record) -> {
          if (record.instance().sourceProject() != null) {
            withInstance.put(approach, record);
          }
        });
    checkComparable(
        first, withInstance, "source project", record -> record.instance().sourceProject());

    final Map<String, String> skipped = new LinkedHashMap<>();
    final Map<String, RunRecord> bases = new LinkedHashMap<>();
    for (final String base : factors.keySet()) {
      final RunRecord record = records.get(StudySummary.BASES.get(base));
      if (record == null) {
        skipped.put(base, "no " + StudySummary.BASES.get(base) + " record in this run");
      } else {
        bases.put(base, record);
      }
    }
    final Map<String, RunRecord> ok = new LinkedHashMap<>();
    bases.forEach(
        (base, record) -> {
          if (record.isOk() && record.front().size() > 0) {
            ok.put(base, record);
          }
        });
    final double[] shortest = shortest(ok);

    final RunRecord constant = ok.get(ApproachNames.CONSTANT);
    final Map<String, Competitor> judged = new LinkedHashMap<>();
    final Map<String, double[][]> statedPromises = new LinkedHashMap<>();
    for (final Map.Entry<String, RunRecord> entry : bases.entrySet()) {
      final String base = entry.getKey();
      final RunRecord record = entry.getValue();
      for (final Map.Entry<String, Double> rung : factors.get(base).entrySet()) {
        final String name = StudySummary.competitorName(base, rung.getKey());
        Judged values = Judged.NONE;
        Gaps gaps = Gaps.NONE;
        if (ok.containsKey(base)) {
          final double[][] stated = promises(record, rung.getValue());
          values = judgePromises(record.front().realised(), stated, shortest);
          statedPromises.put(name, stated);
          if (constant != null) {
            gaps = gaps(values, stated, constant, shortest);
          }
        }
        judged.put(name, competitor(base, rung.getKey(), rung.getValue(), record, values, gaps));
      }
    }
    final List<String> front = threeFactorFront(judged);
    final Map<String, Competitor> competitors = new LinkedHashMap<>();
    judged.forEach(
        (name, competitor) -> competitors.put(name, onFront(competitor, front.contains(name))));

    final Map<String, BaseStatus> baseStatuses = new LinkedHashMap<>();
    bases.forEach(
        (base, record) ->
            baseStatuses.put(
                base,
                new BaseStatus(
                    StudySummary.BASES.get(base),
                    record.status(),
                    record.reason(),
                    record.front().size())));
    return new StudySummary(
        StudySummary.SCHEMA,
        first.benchmark(),
        first.run(),
        first.seeds().run(),
        first.nEvals().requested(),
        RunRecord.OBJECTIVES,
        StudySummary.QUANTILE_METHOD,
        factors,
        baseStatuses,
        skipped,
        new Pair(shortest[0], shortest[1]),
        competitors,
        front,
        againstOracle(records.get(ApproachNames.ORACLE), ok, statedPromises),
        now());
  }

  /**
   * An extra (the uncalibrated regression or the probabilistic approach), judged like a competitor
   * but kept out of the summary.
   */
  public record Extra(String approach, Competitor judged, double promiseAgainstCeiling) {}

  /**
   * Judges each extra stored in the run against the run's shortest realised values, with its gaps
   * against the matched constant. An extra whose record failed is reported unjudged.
   */
  public static Map<String, Extra> extras(
      final Map<String, RunRecord> records, final StudySummary summary) {
    final double[] shortest = {
      summary.shortestRealised().cost(), summary.shortestRealised().duration()
    };
    final boolean known = Double.isFinite(shortest[0]) && Double.isFinite(shortest[1]);
    final RunRecord constant = records.get(StudySummary.BASES.get(ApproachNames.CONSTANT));
    final boolean constantOk =
        constant != null && constant.isOk() && constant.front().size() > 0;
    final Map<String, Extra> extras = new LinkedHashMap<>();
    for (final String name : StudySummary.EXTRAS) {
      final String approach = EXTRA_APPROACHES.get(name);
      final double factor = EXTRA_FACTORS.getOrDefault(name, Double.NaN);
      final RunRecord record = records.get(approach);
      if (record == null) {
        continue;
      }
      Competitor judged = competitor(null, null, factor, record, Judged.NONE, Gaps.NONE);
      double againstCeiling = Double.NaN;
      if (record.isOk() && record.front().size() > 0 && known) {
        final double[][] stated =
            Double.isNaN(factor) ? record.front().promises() : promises(record, factor);
        final Judged values = judgePromises(record.front().realised(), stated, shortest);
        final Gaps gaps = constantOk ? gaps(values, stated, constant, shortest) : Gaps.NONE;
        judged = competitor(null, null, factor, record, values, gaps);
        final Map<String, Competitor> rivals = new LinkedHashMap<>(summary.competitors());
        rivals.put(name, judged);
        judged = onFront(judged, threeFactorFront(rivals).contains(name));
        if (summary.oracle().shortestRealised() != null) {
          againstCeiling =
              promiseAgainstCeiling(stated, summary.oracle().shortestRealised().duration());
        }
      }
      extras.put(name, new Extra(approach, judged, againstCeiling));
    }
    return extras;
  }

  /**
   * The run against the oracle. Regret per estimator: its lowest realised cost and shortest
   * realised duration over the oracle's, and 1 - its hypervolume over the oracle's. Not clipped,
   * since NSGA-II is a heuristic and can beat the oracle. Skipped, with the cause, without an ok
   * oracle front.
   */
  private static StudySummary.Oracle againstOracle(
      final RunRecord oracle,
      final Map<String, RunRecord> ok,
      final Map<String, double[][]> statedPromises) {
    if (oracle == null) {
      return StudySummary.Oracle.skipped("no oracle record in this run");
    }
    final String skipped =
        !oracle.isOk()
            ? "the oracle failed: " + oracle.reason()
            : oracle.front().size() == 0 ? "the oracle's front is empty" : null;
    if (skipped != null) {
      return new StudySummary.Oracle(
          ApproachNames.ORACLE,
          oracle.status(),
          oracle.reason(),
          skipped,
          null,
          Map.of(),
          Map.of());
    }
    final double[][] oracleFront = oracle.front().realised();
    final double[] oracleBest = best(oracleFront);
    final Map<String, double[][]> fronts = new LinkedHashMap<>();
    ok.forEach((base, record) -> fronts.put(base, record.front().realised()));
    fronts.put(ApproachNames.ORACLE, oracleFront);
    final Map<String, Double> ratio = Hypervolume.of(fronts).ratio();
    final Map<String, StudySummary.Regret> regret = new LinkedHashMap<>();
    ok.forEach(
        (base, record) -> {
          final double[] best = best(record.front().realised());
          regret.put(
              base,
              new StudySummary.Regret(
                  best[0] / oracleBest[0],
                  best[1] / oracleBest[1],
                  1 - ratio.get(base) / ratio.get(ApproachNames.ORACLE)));
        });
    final Map<String, Double> againstCeiling = new LinkedHashMap<>();
    statedPromises.forEach(
        (name, stated) -> againstCeiling.put(name, promiseAgainstCeiling(stated, oracleBest[1])));
    return new StudySummary.Oracle(
        ApproachNames.ORACLE,
        oracle.status(),
        oracle.reason(),
        null,
        new Pair(oracleBest[0], oracleBest[1]),
        regret,
        againstCeiling);
  }

  /** Median promised duration over the oracle's shortest realised duration. */
  static double promiseAgainstCeiling(
      final double[][] promised, final double oracleShortestDuration) {
    return TccData.median(column(promised, 1)) / oracleShortestDuration;
  }

  /** A front's lowest cost and shortest duration. */
  private static double[] best(final double[][] front) {
    final double[] best = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
    for (final double[] plan : front) {
      best[0] = Math.min(best[0], plan[0]);
      best[1] = Math.min(best[1], plan[1]);
    }
    return best;
  }

  /** A competitor's promises (P x 2): its estimator's stored plan values times the factor. */
  public static double[][] promises(final RunRecord record, final double factor) {
    if (!RunRecord.PROMISE_PLAN.equals(record.planning().promise())) {
      throw new IllegalArgumentException(
          record.approach() + ": a base's record must promise its plan's own values");
    }
    final double[][] stored = record.front().promises();
    final double[][] promises = new double[stored.length][];
    for (int i = 0; i < stored.length; i++) {
      promises[i] = new double[] {stored[i][0] * factor, stored[i][1] * factor};
    }
    return promises;
  }

  /**
   * One front's three factors and its realised over promised duration.
   *
   * @param met the share of plans whose realised cost and duration are both at most the promise
   * @param promisedCost median promised cost over the run's shortest realised cost
   * @param promisedDuration median promised duration over the run's shortest realised duration
   * @param realisedOverPromisedDuration median over plans of realised over promised duration
   */
  public record Judged(
      double met,
      double promisedCost,
      double promisedDuration,
      double realisedOverPromisedDuration) {

    /** The values of a front that was not judged. */
    static final Judged NONE = new Judged(Double.NaN, Double.NaN, Double.NaN, Double.NaN);
  }

  /**
   * The judged competitors that no other one matches or beats on met share (higher is better),
   * promised duration and promised cost (lower is better). Ties are all kept.
   */
  static List<String> threeFactorFront(final Map<String, Competitor> competitors) {
    final Map<String, double[]> points = new LinkedHashMap<>();
    competitors.forEach(
        (name, c) -> {
          if (c.isJudged()) {
            points.put(name, new double[] {-c.met(), c.promisedDuration(), c.promisedCost()});
          }
        });
    final List<String> front = new ArrayList<>();
    points.forEach(
        (name, point) -> {
          final boolean dominated =
              points.entrySet().stream()
                  .anyMatch(
                      other -> !other.getKey().equals(name) && dominates(other.getValue(), point));
          if (!dominated) {
            front.add(name);
          }
        });
    return front;
  }

  private static boolean dominates(final double[] a, final double[] b) {
    boolean strictly = false;
    for (int k = 0; k < a.length; k++) {
      if (!(a[k] <= b[k])) {
        return false;
      }
      strictly |= a[k] < b[k];
    }
    return strictly;
  }

  /**
   * The constant with its factor scaled so that its median promised duration equals a competitor's,
   * with its met share and promise sizes at that factor.
   */
  public record MatchedConstant(
      double factor, double met, double promisedCost, double promisedDuration) {}

  /**
   * Since the schedule does not depend on the factor, scaling the constant's promises by the ratio
   * of the median promised durations gives the constant promising exactly the competitor's
   * duration, with no interpolation.
   */
  public static MatchedConstant matchedConstant(
      final double[][] constantRealised,
      final double[][] constantPromises,
      final double[][] promised,
      final double[] shortest) {
    final double factor =
        TccData.median(column(promised, 1)) / TccData.median(column(constantPromises, 1));
    final double[][] scaled = new double[constantPromises.length][];
    for (int i = 0; i < scaled.length; i++) {
      scaled[i] = new double[] {constantPromises[i][0] * factor, constantPromises[i][1] * factor};
    }
    final Judged judged = judgePromises(constantRealised, scaled, shortest);
    return new MatchedConstant(
        factor, judged.met(), judged.promisedCost(), judged.promisedDuration());
  }

  /**
   * A front's gaps against the matched constant: {@code gap} is its met share minus the constant's
   * (above 0 is better) and {@code costGap} its promised cost minus the constant's, over the run's
   * shortest realised cost (below 0 is better).
   */
  record Gaps(double matchedFactor, double gap, double costGap) {

    /** Without a judged constant there is no gap. */
    static final Gaps NONE = new Gaps(Double.NaN, Double.NaN, Double.NaN);
  }

  /** A judged front's gaps, from its values and promises, against an ok constant's record. */
  static Gaps gaps(
      final Judged judged,
      final double[][] promised,
      final RunRecord constant,
      final double[] shortest) {
    final MatchedConstant matched =
        matchedConstant(
            constant.front().realised(), promises(constant, 1.0), promised, shortest);
    return new Gaps(
        matched.factor(),
        judged.met() - matched.met(),
        judged.promisedCost() - matched.promisedCost());
  }

  private static Competitor competitor(
      final String base,
      final String rung,
      final double factor,
      final RunRecord record,
      final Judged values,
      final Gaps gaps) {
    return new Competitor(
        base,
        rung,
        factor,
        record.status(),
        record.reason(),
        values.met(),
        values.promisedCost(),
        values.promisedDuration(),
        values.realisedOverPromisedDuration(),
        gaps.matchedFactor(),
        gaps.gap(),
        gaps.costGap(),
        false);
  }

  private static Competitor onFront(final Competitor c, final boolean onFront) {
    return new Competitor(
        c.base(),
        c.rung(),
        c.factor(),
        c.status(),
        c.reason(),
        c.met(),
        c.promisedCost(),
        c.promisedDuration(),
        c.realisedOverPromisedDuration(),
        c.matchedFactor(),
        c.gap(),
        c.costGap(),
        onFront);
  }

  /**
   * One front's judged values, from its plans' realised and promised (cost, duration) and the run's
   * shortest realised values.
   */
  public static Judged judgePromises(
      final double[][] realised, final double[][] promised, final double[] shortest) {
    final int plans = realised.length;
    int met = 0;
    final double[] ratio = new double[plans];
    for (int i = 0; i < plans; i++) {
      if (atMost(realised[i][0], promised[i][0]) && atMost(realised[i][1], promised[i][1])) {
        met++;
      }
      ratio[i] = realised[i][1] / promised[i][1];
    }
    return new Judged(
        met / (double) plans,
        TccData.median(column(promised, 0)) / shortest[0],
        TccData.median(column(promised, 1)) / shortest[1],
        TccData.median(ratio));
  }

  /** Realised at most promised, with a relative tolerance of 1e-12 for rounding. */
  public static boolean atMost(final double realised, final double promised) {
    return realised <= promised || Math.abs(realised - promised) <= 1e-12 * Math.abs(promised);
  }

  private static double[] shortest(final Map<String, RunRecord> ok) {
    final double[] shortest = {Double.NaN, Double.NaN};
    for (final RunRecord record : ok.values()) {
      for (final double[] plan : record.front().realised()) {
        for (int k = 0; k < 2; k++) {
          shortest[k] = Double.isNaN(shortest[k]) ? plan[k] : Math.min(shortest[k], plan[k]);
        }
      }
    }
    return shortest;
  }

  private static double[] column(final double[][] pairs, final int k) {
    final double[] column = new double[pairs.length];
    for (int i = 0; i < pairs.length; i++) {
      column[i] = pairs[i][k];
    }
    return column;
  }

  private static void checkComparable(
      final RunRecord first,
      final Map<String, RunRecord> bases,
      final String key,
      final Function<RunRecord, Object> value) {
    final Set<Object> values = bases.values().stream().map(value).collect(Collectors.toSet());
    if (values.size() > 1) {
      throw new IllegalArgumentException(
          first.benchmark()
              + " run "
              + first.run()
              + ": base records with different "
              + key
              + "s cannot be compared");
    }
  }

  private static String now() {
    return OffsetDateTime.now(ZoneOffset.UTC)
        .truncatedTo(ChronoUnit.SECONDS)
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx"));
  }
}
