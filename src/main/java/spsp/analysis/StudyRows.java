package spsp.analysis;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import spsp.planning.ApproachNames;
import spsp.study.Hypervolume;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;
import spsp.study.StudyJudging;
import spsp.study.StudySummary;

/**
 * The main study read back from a results folder, the input of every table: one row
 * per (benchmark instance, run, competitor or extra), per (benchmark instance, run, schedule) with
 * its realised-outcome hypervolume ratio, per (benchmark instance, run, base) with its regret
 * against the oracle, and per (benchmark instance, run, factor) on the constant's exact curve.
 *
 * <p>The competitors come from each run's study summary; the extras, the hypervolume and the
 * constant's curve are judged the same way from the run's records.
 *
 * @param competitors one row per (benchmark instance, run, competitor or extra)
 * @param hypervolume one row per (benchmark instance, run, schedule): each base and the
 *     probabilistic extra, against the union of the three bases' realised fronts
 * @param summaries the study summary of each run, in the order the runs were read
 * @param regret one row per (benchmark instance, run, base) of the runs with an ok oracle and an
 *     ok base
 * @param constantCurve one row per (benchmark instance, run, factor of {@link #CURVE_FACTORS}) of
 *     the runs with an ok constant: the exact curve the matched constant moves along
 */
public record StudyRows(
    List<CompetitorRow> competitors,
    List<HypervolumeRow> hypervolume,
    Map<RunKey, StudySummary> summaries,
    List<RegretRow> regret,
    List<CurveRow> constantCurve) {

  /** The constant's factors on its curve: 0.5 to 4.5 in steps of 0.02. */
  public static final List<Double> CURVE_FACTORS = curveFactors();

  private static final Pattern BENCHMARK = Pattern.compile("inst(\\d+)-(\\d+)-\\d+-\\d+");

  public StudyRows {
    competitors = List.copyOf(competitors);
    hypervolume = List.copyOf(hypervolume);
    summaries = Collections.unmodifiableMap(new LinkedHashMap<>(summaries));
    regret = List.copyOf(regret);
    constantCurve = List.copyOf(constantCurve);
  }

  /** A run of a benchmark instance, ordered by benchmark name then run. */
  public record RunKey(String benchmark, int run) implements Comparable<RunKey> {

    @Override
    public int compareTo(final RunKey other) {
      final int byName = benchmark.compareTo(other.benchmark);
      return byName != 0 ? byName : Integer.compare(run, other.run);
    }
  }

  /**
   * A competitor (or an extra) in one run. {@code base} and {@code rung} are null for an extra;
   * values are NaN when not judged; the gaps are against the matched constant, NaN when
   * it or the constant failed; {@code promiseAgainstCeiling} is NaN without an ok oracle.
   */
  public record CompetitorRow(
      String benchmark,
      int t,
      int e,
      int run,
      String competitor,
      boolean extra,
      String base,
      String rung,
      double factor,
      String status,
      double met,
      double promisedDuration,
      double promisedCost,
      double realisedOverPromisedDuration,
      boolean onFront,
      double matchedFactor,
      double gap,
      double costGap,
      double promiseAgainstCeiling,
      String sourceProject) {

    public boolean isOk() {
      return RunRecord.OK.equals(status);
    }

    /** One of the per-run metrics by its column name: met, promised_duration or gap. */
    double metric(final String name) {
      return switch (name) {
        case "met" -> met;
        case "promised_duration" -> promisedDuration;
        case "gap" -> gap;
        default -> throw new IllegalArgumentException("no metric " + name);
      };
    }
  }

  /** A schedule's realised-outcome hypervolume ratio in one run, NaN when it failed. */
  public record HypervolumeRow(
      String benchmark,
      int t,
      int e,
      int run,
      String schedule,
      boolean extra,
      double hypervolume) {}

  /** A base's regret against the oracle in one run. */
  public record RegretRow(
      String benchmark,
      int t,
      int e,
      int run,
      String sourceProject,
      String base,
      double duration,
      double cost,
      double hypervolume) {

    /** One regret by its kind: duration, cost or hypervolume. */
    double of(final String kind) {
      return switch (kind) {
        case "duration" -> duration;
        case "cost" -> cost;
        case "hypervolume" -> hypervolume;
        default -> throw new IllegalArgumentException("no regret " + kind);
      };
    }
  }

  /** The constant at one factor in one run: its met share and promise sizes. */
  public record CurveRow(
      String benchmark,
      int run,
      double factor,
      double met,
      double promisedDuration,
      double promisedCost) {}

  /** (T, E) from a Málaga name inst{T}-{E}-{S}-{M}. */
  public static int[] benchmarkSize(final String benchmark) {
    final Matcher match = BENCHMARK.matcher(benchmark);
    if (!match.matches()) {
      throw new IllegalArgumentException("not a Málaga benchmark instance name: " + benchmark);
    }
    return new int[] {Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2))};
  }

  /**
   * Reads every run folder of the store. Each run needs its study summary, written from the same
   * records by this version: a missing one, one of an older schema, or one whose base or oracle
   * statuses differ from the records, is refused with a hint to run {@code summarise-study}.
   */
  public static StudyRows collect(final RecordsStore store) {
    final List<CompetitorRow> competitors = new ArrayList<>();
    final List<HypervolumeRow> hypervolume = new ArrayList<>();
    final List<RegretRow> regret = new ArrayList<>();
    final List<CurveRow> curve = new ArrayList<>();
    final Map<RunKey, StudySummary> summaries = new LinkedHashMap<>();
    for (final Path folder : store.runDirs()) {
      final Map<String, RunRecord> records = store.readRun(folder);
      if (records.isEmpty()) {
        continue;
      }
      final RunRecord first = records.values().iterator().next();
      final String benchmark = first.benchmark();
      final int run = first.run();
      final StudySummary summary = checkedSummary(store, folder, records, benchmark, run);
      summaries.put(new RunKey(benchmark, run), summary);
      final int[] size = benchmarkSize(benchmark);
      // a record that failed before building its instance has no source project
      final String project =
          records.values().stream()
              .map(record -> record.instance().sourceProject())
              .filter(Objects::nonNull)
              .findFirst()
              .orElse(null);
      final Map<String, Double> againstCeiling = summary.oracle().promiseAgainstCeiling();
      summary
          .competitors()
          .forEach(
              (name, c) ->
                  competitors.add(
                      new CompetitorRow(
                          benchmark, size[0], size[1], run, name, false, c.base(), c.rung(),
                          c.factor(), c.status(), c.met(), c.promisedDuration(),
                          c.promisedCost(), c.realisedOverPromisedDuration(), c.onFront(),
                          c.matchedFactor(), c.gap(), c.costGap(),
                          againstCeiling.getOrDefault(name, Double.NaN), project)));
      StudyJudging.extras(records, summary)
          .forEach(
              (name, extra) -> {
                final StudySummary.Competitor c = extra.judged();
                competitors.add(
                    new CompetitorRow(
                        benchmark, size[0], size[1], run, name, true, null, null, c.factor(),
                        c.status(), c.met(), c.promisedDuration(), c.promisedCost(),
                        c.realisedOverPromisedDuration(), c.onFront(), c.matchedFactor(),
                        c.gap(), c.costGap(), extra.promiseAgainstCeiling(), project));
              });
      hypervolumes(records)
          .forEach(
              (schedule, ratio) ->
                  hypervolume.add(
                      new HypervolumeRow(
                          benchmark, size[0], size[1], run, schedule,
                          !StudySummary.BASES.containsKey(schedule), ratio)));
      summary
          .oracle()
          .regret()
          .forEach(
              (base, r) ->
                  regret.add(
                      new RegretRow(
                          benchmark, size[0], size[1], run, project, base, r.duration(),
                          r.cost(), r.hypervolume())));
      curve.addAll(constantCurve(benchmark, run, records, summary));
    }
    return new StudyRows(competitors, hypervolume, summaries, regret, curve);
  }

  private static StudySummary checkedSummary(
      final RecordsStore store,
      final Path folder,
      final Map<String, RunRecord> records,
      final String benchmark,
      final int run) {
    final String where = benchmark + " run " + run;
    final StudySummary summary =
        store
            .readStudySummary(folder)
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        where + " has no study summary (" + store.studySummaryPath(benchmark, run)
                            + "); run `spsp summarise-study` first"));
    if (summary.schema() != StudySummary.SCHEMA) {
      throw new IllegalStateException(
          where + ": the study summary is of an older schema; run `spsp summarise-study` again");
    }
    final Map<String, String> stored = new LinkedHashMap<>();
    StudySummary.BASES.forEach(
        (base, approach) -> {
          if (records.containsKey(approach)) {
            stored.put(base, records.get(approach).status());
          }
        });
    final Map<String, String> summarised = new LinkedHashMap<>();
    summary.bases().forEach((base, status) -> summarised.put(base, status.status()));
    final RunRecord oracle = records.get(ApproachNames.ORACLE);
    final String oracleStatus = oracle == null ? null : oracle.status();
    if (!summarised.equals(stored) || !Objects.equals(summary.oracle().status(), oracleStatus)) {
      throw new IllegalStateException(
          where + ": the study summary does not match the records; run `spsp summarise-study`"
              + " again");
    }
    return summary;
  }

  /**
   * Schedule to its realised-outcome hypervolume ratio (NaN for a failed one), for the schedules
   * stored in the run. The reference front is the union of the three bases' realised fronts only;
   * the probabilistic extra is measured against it, so its ratio can exceed 1.
   */
  private static Map<String, Double> hypervolumes(final Map<String, RunRecord> records) {
    final Map<String, double[][]> bases = new LinkedHashMap<>();
    final Map<String, double[][]> measured = new LinkedHashMap<>();
    final List<String> stored = new ArrayList<>();
    Names.HYPERVOLUME_SCHEDULES.forEach(
        (schedule, approach) -> {
          final RunRecord record = records.get(approach);
          if (record == null) {
            return;
          }
          stored.add(schedule);
          final double[][] realised = record.isOk() ? record.front().realised() : new double[0][];
          (StudySummary.BASES.containsKey(schedule) ? bases : measured).put(schedule, realised);
        });
    final Map<String, Double> ratios = Hypervolume.of(bases, measured).ratio();
    final Map<String, Double> bySchedule = new LinkedHashMap<>();
    stored.forEach(schedule -> bySchedule.put(schedule, ratios.getOrDefault(schedule, Double.NaN)));
    return bySchedule;
  }

  /**
   * The constant's met share and promise sizes at every factor of {@link #CURVE_FACTORS} in one
   * run (none when the constant failed): its stored plans' promises times the factor against their
   * realised values.
   */
  private static List<CurveRow> constantCurve(
      final String benchmark,
      final int run,
      final Map<String, RunRecord> records,
      final StudySummary summary) {
    final RunRecord record = records.get(StudySummary.BASES.get(ApproachNames.CONSTANT));
    final double[] shortest = {
      summary.shortestRealised().cost(), summary.shortestRealised().duration()
    };
    if (record == null
        || !record.isOk()
        || record.front().size() == 0
        || !Double.isFinite(shortest[0])
        || !Double.isFinite(shortest[1])) {
      return List.of();
    }
    final List<CurveRow> rows = new ArrayList<>();
    for (final double factor : CURVE_FACTORS) {
      final StudyJudging.Judged judged =
          StudyJudging.judgePromises(
              record.front().realised(), StudyJudging.promises(record, factor), shortest);
      rows.add(
          new CurveRow(
              benchmark, run, factor, judged.met(), judged.promisedDuration(),
              judged.promisedCost()));
    }
    return rows;
  }

  private static List<Double> curveFactors() {
    final List<Double> factors = new ArrayList<>();
    for (int hundredths = 50; hundredths <= 450; hundredths += 2) {
      factors.add(hundredths / 100.0);
    }
    return List.copyOf(factors);
  }
}
