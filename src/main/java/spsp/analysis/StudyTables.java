package spsp.analysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.DoublePredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import spsp.analysis.StudyRows.CompetitorRow;
import spsp.study.StudySummary;

/**
 * The study's tables as pure functions of the {@link StudyRows}. The main result is the gaps
 * against the matched constant ({@link #gap}, {@link #gapTests}, {@link #gapSummary}); the
 * same-rung comparisons, the three-factor front, the hypervolume and the regret are supporting
 * results.
 *
 * <p>Medians and means skip missing values; quartiles are linear quantiles (Hyndman and Fan type
 * 7).
 */
public final class StudyTables {

  /** The significance level of every test. */
  public static final double ALPHA = 0.05;

  private StudyTables() {}

  // --- helpers ------------------------------------------------------------------------------

  /** Rows grouped by a key, the groups in order of first appearance. */
  static <R, K> Map<K, List<R>> groups(final List<R> rows, final Function<R, K> key) {
    final Map<K, List<R>> groups = new LinkedHashMap<>();
    rows.forEach(row -> groups.computeIfAbsent(key.apply(row), k -> new ArrayList<>()).add(row));
    return groups;
  }

  static <R> double[] values(final List<R> rows, final ToDoubleFunction<R> value) {
    return rows.stream().mapToDouble(value).toArray();
  }

  static <R> List<R> where(final List<R> rows, final Predicate<R> keep) {
    return rows.stream().filter(keep).toList();
  }

  /** {prefix}_median, {prefix}_p25, {prefix}_p75 of the values into {@code cells}. */
  static void quartiles(
      final Map<String, Object> cells, final String prefix, final double[] values) {
    cells.put(prefix + "_median", values.length == 0 ? Double.NaN : Statistics.median(values));
    cells.put(prefix + "_p25", Statistics.quantile(values, 0.25));
    cells.put(prefix + "_p75", Statistics.quantile(values, 0.75));
  }

  static List<String> quartileColumns(final String prefix) {
    return List.of(prefix + "_median", prefix + "_p25", prefix + "_p75");
  }

  private static int rank(final String competitor) {
    final int rank = Names.competitorOrder().indexOf(competitor);
    return rank < 0 ? Integer.MAX_VALUE : rank;
  }

  private static int benchmarks(final List<CompetitorRow> rows) {
    return (int) rows.stream().map(CompetitorRow::benchmark).distinct().count();
  }

  // --- competitors ----------------------------------------------------------------------------

  /**
   * Per competitor and extra (and per benchmark-instance size T, E): the benchmark instances and
   * runs judged and how many of those failed; over the ok runs, the mean met share, the median and
   * quartiles of promised duration and cost, and the median realised / promised duration; over
   * every judged run, the share on the front; over the ok runs with an ok oracle ({@code
   * with_oracle}), the median and quartiles of the promise against the ceiling.
   */
  public static Table competitors(final StudyRows rows, final boolean bySize) {
    final List<String> columns = new ArrayList<>();
    if (bySize) {
      columns.addAll(List.of("T", "E"));
    }
    columns.addAll(
        List.of(
            "competitor", "label", "extra", "base", "rung", "factor", "benchmarks", "runs",
            "failed", "on_front", "met"));
    columns.addAll(quartileColumns("promised_duration"));
    columns.addAll(quartileColumns("promised_cost"));
    columns.addAll(List.of("realised_over_promised_duration", "with_oracle"));
    columns.addAll(quartileColumns("promise_against_ceiling"));
    final Map<List<Object>, List<CompetitorRow>> groups =
        groups(
            rows.competitors(),
            row ->
                bySize ? List.of(row.t(), row.e(), row.competitor()) : List.of(row.competitor()));
    final List<Map.Entry<List<Object>, List<CompetitorRow>>> sorted =
        new ArrayList<>(groups.entrySet());
    Comparator<Map.Entry<List<Object>, List<CompetitorRow>>> order =
        Comparator.comparingInt(entry -> rank(entry.getValue().get(0).competitor()));
    if (bySize) {
      order =
          Comparator.<Map.Entry<List<Object>, List<CompetitorRow>>>comparingInt(
                  entry -> entry.getValue().get(0).t())
              .thenComparingInt(entry -> entry.getValue().get(0).e())
              .thenComparing(order);
    }
    sorted.sort(order);
    final Table table = new Table(columns);
    for (final Map.Entry<List<Object>, List<CompetitorRow>> entry : sorted) {
      final List<CompetitorRow> every = entry.getValue();
      final CompetitorRow first = every.get(0);
      final List<CompetitorRow> ok = where(every, CompetitorRow::isOk);
      final List<CompetitorRow> withOracle =
          where(ok, row -> !Double.isNaN(row.promiseAgainstCeiling()));
      final Map<String, Object> cells = new LinkedHashMap<>();
      if (bySize) {
        cells.put("T", first.t());
        cells.put("E", first.e());
      }
      cells.put("competitor", first.competitor());
      cells.put("label", Names.competitorLabel(first.competitor()));
      cells.put("extra", first.extra());
      cells.put("base", first.base());
      cells.put("rung", first.rung());
      cells.put("factor", first.factor());
      cells.put("benchmarks", benchmarks(every));
      cells.put("runs", every.size());
      cells.put("failed", every.size() - ok.size());
      cells.put("on_front", Statistics.mean(values(every, row -> row.onFront() ? 1 : 0)));
      cells.put("met", Statistics.mean(values(ok, CompetitorRow::met)));
      quartiles(cells, "promised_duration", values(ok, CompetitorRow::promisedDuration));
      quartiles(cells, "promised_cost", values(ok, CompetitorRow::promisedCost));
      cells.put(
          "realised_over_promised_duration",
          Statistics.median(values(ok, CompetitorRow::realisedOverPromisedDuration)));
      cells.put("with_oracle", withOracle.size());
      quartiles(
          cells,
          "promise_against_ceiling",
          values(withOracle, CompetitorRow::promiseAgainstCeiling));
      table.add(cells);
    }
    return table;
  }

  // --- paired comparisons -----------------------------------------------------------------------

  /** Per-run metric of the paired comparisons, and whether higher is better. */
  static final Map<String, Boolean> STUDY_METRICS = metrics();

  /** The outcomes of a paired comparison. */
  public static final List<String> OUTCOMES = List.of("better", "same", "worse", "too few pairs");

  private static Map<String, Boolean> metrics() {
    final Map<String, Boolean> metrics = new LinkedHashMap<>();
    metrics.put("met", true);
    metrics.put("promised_duration", false);
    return metrics;
  }

  /** The non-extra rows of each benchmark instance, by benchmark name. */
  private static Map<String, List<CompetitorRow>> byBenchmark(final StudyRows rows) {
    final Map<String, List<CompetitorRow>> byBenchmark = new TreeMap<>();
    for (final CompetitorRow row : rows.competitors()) {
      if (!row.extra()) {
        byBenchmark.computeIfAbsent(row.benchmark(), k -> new ArrayList<>()).add(row);
      }
    }
    return byBenchmark;
  }

  /**
   * A benchmark instance's per-run values of one metric: run (in order) to competitor to value,
   * NaN where missing.
   */
  private static Map<Integer, Map<String, Double>> pivot(
      final List<CompetitorRow> rows, final String metric) {
    final Map<Integer, Map<String, Double>> pivot = new TreeMap<>();
    for (final CompetitorRow row : rows) {
      pivot.computeIfAbsent(row.run(), k -> new LinkedHashMap<>())
          .put(row.competitor(), row.metric(metric));
    }
    return pivot;
  }

  private static double cell(final Map<String, Double> run, final String competitor) {
    return run.getOrDefault(competitor, Double.NaN);
  }

  /**
   * Per benchmark instance and metric, at each rung, each compared base against its reference
   * base, paired by run: Wilcoxon signed-rank, Vargha-Delaney A12 = P(base better) and Holm's
   * correction over the comparisons of that benchmark instance and metric. Runs where either base
   * failed are dropped and counted. outcome: the compared base better, the same or worse (Holm p <
   * {@link #ALPHA}, direction from A12), or too few pairs.
   */
  public static Table pairedTests(final StudyRows rows) {
    final Table table =
        new Table(
            List.of(
                "benchmark", "T", "E", "metric", "rung", "base", "reference", "comparison",
                "pairs", "differing", "dropped", "median_base", "median_reference", "statistic",
                "p", "a12", "p_holm", "outcome"));
    for (final Map.Entry<String, List<CompetitorRow>> entry : byBenchmark(rows).entrySet()) {
      final List<CompetitorRow> ofBenchmark = entry.getValue();
      for (final Map.Entry<String, Boolean> metric : STUDY_METRICS.entrySet()) {
        final Map<Integer, Map<String, Double>> values = pivot(ofBenchmark, metric.getKey());
        final List<Map<String, Object>> block = new ArrayList<>();
        for (final String rung : StudySummary.RUNGS) {
          for (final Names.Comparison comparison : Names.COMPARISONS) {
            final String name = StudySummary.competitorName(comparison.base(), rung);
            final String reference = StudySummary.competitorName(comparison.reference(), rung);
            final List<Double> base = new ArrayList<>();
            final List<Double> other = new ArrayList<>();
            for (final Map<String, Double> run : values.values()) {
              final double x = cell(run, name);
              final double y = cell(run, reference);
              if (!Double.isNaN(x) && !Double.isNaN(y)) {
                base.add(x);
                other.add(y);
              }
            }
            final double[] x = base.stream().mapToDouble(Double::doubleValue).toArray();
            final double[] y = other.stream().mapToDouble(Double::doubleValue).toArray();
            final Statistics.SignedRank test = Statistics.signedRank(x, y);
            final Map<String, Object> cells = new LinkedHashMap<>();
            cells.put("benchmark", entry.getKey());
            cells.put("T", ofBenchmark.get(0).t());
            cells.put("E", ofBenchmark.get(0).e());
            cells.put("metric", metric.getKey());
            cells.put("rung", rung);
            cells.put("base", comparison.base());
            cells.put("reference", comparison.reference());
            cells.put(
                "comparison",
                Names.competitorLabel(name) + " vs " + Names.competitorLabel(reference));
            cells.put("pairs", x.length);
            cells.put("differing", test.differing());
            cells.put("dropped", values.size() - x.length);
            cells.put("median_base", Statistics.median(x));
            cells.put("median_reference", Statistics.median(y));
            cells.put("statistic", test.statistic());
            cells.put("p", test.p());
            final boolean lowerIsBetter = !metric.getValue();
            cells.put("a12", x.length == 0 ? Double.NaN : Statistics.a12(x, y, lowerIsBetter));
            block.add(cells);
          }
        }
        final double[] adjusted = Statistics.holm(values(block, cells -> (Double) cells.get("p")));
        for (int i = 0; i < block.size(); i++) {
          final Map<String, Object> cells = block.get(i);
          cells.put("p_holm", adjusted[i]);
          cells.put("outcome", pairedOutcome(adjusted[i], (Double) cells.get("a12")));
          table.add(cells);
        }
      }
    }
    return table;
  }

  private static String pairedOutcome(final double pHolm, final double a12) {
    if (Double.isNaN(pHolm)) {
      return "too few pairs";
    }
    if (pHolm >= ALPHA || a12 == 0.5) {
      return "same";
    }
    return a12 > 0.5 ? "better" : "worse";
  }

  /**
   * Per group of {@code keys} (in order of appearance): the benchmark instances tested and how many
   * had each of {@code outcomes}, with the first value of {@code firstOf} and the sum of {@code
   * sumOf} over the group.
   */
  private static Table countOutcomes(
      final Table tests,
      final List<String> keys,
      final List<String> outcomes,
      final String firstOf,
      final String sumOf,
      final List<String> columns) {
    final Table table = new Table(columns);
    groups(tests.rows(), row -> keys.stream().map(row::get).toList())
        .forEach(
            (key, group) -> {
              final Map<String, Object> cells = new LinkedHashMap<>();
              for (int i = 0; i < keys.size(); i++) {
                cells.put(keys.get(i), key.get(i));
              }
              cells.put(firstOf, group.get(0).get(firstOf));
              cells.put(
                  "benchmarks",
                  (int) group.stream().map(row -> row.get("benchmark")).distinct().count());
              cells.put(sumOf, group.stream().mapToInt(row -> row.integer(sumOf)).sum());
              for (final String outcome : outcomes) {
                cells.put(
                    outcome,
                    (int) group.stream().filter(row -> row.get("outcome").equals(outcome)).count());
              }
              table.add(cells);
            });
    return table;
  }

  /**
   * Per metric, rung and comparison: over how many benchmark instances the compared base was
   * better, the same or worse than the constant, or not tested for lack of pairs.
   */
  public static Table pairedSummary(final Table tests) {
    final List<String> keys = List.of("metric", "rung", "base", "reference");
    final List<String> columns = new ArrayList<>(keys);
    columns.addAll(List.of("comparison", "benchmarks", "pairs"));
    columns.addAll(OUTCOMES);
    return countOutcomes(tests, keys, OUTCOMES, "comparison", "pairs", columns);
  }

  // --- hypervolume, regret and by project ------------------------------------------------------

  /**
   * Per base (and the probabilistic extra): the median and quartiles of its per-run
   * realised-outcome hypervolume ratios, over the runs where it was ok.
   */
  public static Table hypervolume(final StudyRows rows) {
    final List<String> columns =
        new ArrayList<>(List.of("schedule", "label", "extra", "benchmarks", "runs"));
    columns.addAll(quartileColumns("hypervolume"));
    final Table table = new Table(columns);
    final Map<String, List<StudyRows.HypervolumeRow>> groups =
        groups(
            where(rows.hypervolume(), row -> !Double.isNaN(row.hypervolume())),
            StudyRows.HypervolumeRow::schedule);
    for (final String schedule : Names.HYPERVOLUME_SCHEDULES.keySet()) {
      final List<StudyRows.HypervolumeRow> ok = groups.get(schedule);
      if (ok == null) {
        continue;
      }
      final Map<String, Object> cells = new LinkedHashMap<>();
      cells.put("schedule", schedule);
      cells.put("label", Names.scheduleLabel(schedule));
      cells.put("extra", ok.get(0).extra());
      cells.put(
          "benchmarks",
          (int) ok.stream().map(StudyRows.HypervolumeRow::benchmark).distinct().count());
      cells.put("runs", ok.size());
      quartiles(cells, "hypervolume", values(ok, StudyRows.HypervolumeRow::hypervolume));
      table.add(cells);
    }
    return table;
  }

  /** Regret kind to its value when the base is as good as the oracle (a better one is below). */
  static final Map<String, Double> REGRET_KINDS = regretKinds();

  private static Map<String, Double> regretKinds() {
    final Map<String, Double> kinds = new LinkedHashMap<>();
    kinds.put("duration", 1.0);
    kinds.put("cost", 1.0);
    kinds.put("hypervolume", 0.0);
    return kinds;
  }

  /**
   * Per base: the runs with a regret (the base and the oracle both ok), the runs judged without an
   * ok oracle, the median and quartiles of each regret, and the runs in which the base beats the
   * oracle on it (a regret below its {@link #REGRET_KINDS} value; NSGA-II is a heuristic, so the
   * oracle front is not optimal).
   */
  public static Table regret(final StudyRows rows) {
    final List<String> columns =
        new ArrayList<>(List.of("base", "label", "benchmarks", "runs", "without_oracle"));
    REGRET_KINDS.keySet().forEach(kind -> columns.addAll(quartileColumns(kind)));
    REGRET_KINDS.keySet().forEach(kind -> columns.add("beats_" + kind));
    final Table table = new Table(columns);
    final Map<String, List<StudyRows.RegretRow>> groups =
        groups(rows.regret(), StudyRows.RegretRow::base);
    for (final String base : StudySummary.BASES.keySet()) {
      final int withoutOracle =
          (int)
              rows.summaries().values().stream()
                  .filter(s -> s.bases().containsKey(base) && s.oracle().skipped() != null)
                  .count();
      final List<StudyRows.RegretRow> regrets = groups.getOrDefault(base, List.of());
      if (regrets.isEmpty() && withoutOracle == 0) {
        continue;
      }
      final Map<String, Object> cells = new LinkedHashMap<>();
      cells.put("base", base);
      cells.put("label", Names.BASE_LABELS.get(base));
      cells.put(
          "benchmarks",
          (int) regrets.stream().map(StudyRows.RegretRow::benchmark).distinct().count());
      cells.put("runs", regrets.size());
      cells.put("without_oracle", withoutOracle);
      REGRET_KINDS.forEach(
          (kind, even) -> quartiles(cells, kind, values(regrets, row -> row.of(kind))));
      REGRET_KINDS.forEach(
          (kind, even) ->
              cells.put(
                  "beats_" + kind,
                  (int) regrets.stream().filter(row -> row.of(kind) < even).count()));
      table.add(cells);
    }
    return table;
  }

  /**
   * Descriptive, with no tests: per source project of the bound issues, the runs and
   * benchmark instances, and each competitor's met share (mean over its ok runs of that project),
   * one column per competitor; the projects with most runs first.
   */
  public static Table byProject(final StudyRows rows) {
    final List<CompetitorRow> competitors =
        where(rows.competitors(), row -> !row.extra() && row.sourceProject() != null);
    final Map<String, List<CompetitorRow>> byProject =
        new TreeMap<>(groups(competitors, CompetitorRow::sourceProject));
    final List<CompetitorRow> judged =
        where(competitors, row -> row.isOk() && !Double.isNaN(row.met()));
    final List<String> shown =
        Names.competitorOrder().stream()
            .filter(name -> judged.stream().anyMatch(row -> row.competitor().equals(name)))
            .toList();
    final List<String> columns = new ArrayList<>(List.of("source_project", "benchmarks", "runs"));
    columns.addAll(shown);
    final List<Map<String, Object>> table = new ArrayList<>();
    byProject.forEach(
        (project, ofProject) -> {
          final Map<String, Object> cells = new LinkedHashMap<>();
          cells.put("source_project", project);
          cells.put("benchmarks", benchmarks(ofProject));
          cells.put(
              "runs",
              (int)
                  ofProject.stream()
                      .map(row -> new StudyRows.RunKey(row.benchmark(), row.run()))
                      .distinct()
                      .count());
          for (final String name : shown) {
            cells.put(
                name,
                Statistics.mean(
                    values(
                        where(
                            ofProject,
                            row -> row.competitor().equals(name) && row.isOk()),
                        CompetitorRow::met)));
          }
          table.add(cells);
        });
    table.sort(
        Comparator.<Map<String, Object>>comparingInt(cells -> -(Integer) cells.get("runs"))
            .thenComparing(cells -> (String) cells.get("source_project")));
    final Table result = new Table(columns);
    table.forEach(result::add);
    return result;
  }

  // --- the gaps against the matched constant: the main result -----------------------------------

  /** The outcomes of a gap test. */
  public static final List<String> GAP_OUTCOMES =
      List.of("better", "same", "worse", "too few runs");

  /**
   * Per analogy and regression competitor and per extra: the runs judged, how many of them have
   * gaps against the matched constant (it and the constant ok), and the median and quartiles over
   * those of the matched constant's factor, the met-share gap and the cost gap.
   */
  public static Table gap(final StudyRows rows) {
    final List<String> columns =
        new ArrayList<>(
            List.of(
                "competitor", "label", "extra", "base", "rung", "benchmarks", "runs",
                "with_gap"));
    for (final String column : List.of("matched_factor", "gap", "cost_gap")) {
      columns.addAll(quartileColumns(column));
    }
    final Table table = new Table(columns);
    final List<Map.Entry<String, List<CompetitorRow>>> sorted =
        new ArrayList<>(
            groups(where(rows.competitors(), row -> !"constant".equals(row.base())),
                    CompetitorRow::competitor)
                .entrySet());
    sorted.sort(Comparator.comparingInt(entry -> rank(entry.getKey())));
    for (final Map.Entry<String, List<CompetitorRow>> entry : sorted) {
      final List<CompetitorRow> every = entry.getValue();
      final CompetitorRow first = every.get(0);
      final List<CompetitorRow> withGap = where(every, row -> !Double.isNaN(row.gap()));
      final Map<String, Object> cells = new LinkedHashMap<>();
      cells.put("competitor", entry.getKey());
      cells.put("label", Names.competitorLabel(entry.getKey()));
      cells.put("extra", first.extra());
      cells.put("base", first.base());
      cells.put("rung", first.rung());
      cells.put("benchmarks", benchmarks(every));
      cells.put("runs", every.size());
      cells.put("with_gap", withGap.size());
      quartiles(cells, "matched_factor", values(withGap, CompetitorRow::matchedFactor));
      quartiles(cells, "gap", values(withGap, CompetitorRow::gap));
      quartiles(cells, "cost_gap", values(withGap, CompetitorRow::costGap));
      table.add(cells);
    }
    return table;
  }

  /**
   * Per benchmark instance, each analogy and regression competitor's met-share gap against the
   * matched constant tested against 0 over the runs that have one: the one-sample
   * two-sided Wilcoxon signed-rank test of gap != 0, with Holm's correction over the competitors
   * tested in that benchmark instance. Effect: the mean and median gap, and the shares of the runs
   * with a gap above 0 and below 0. Runs without a gap are left out and counted. outcome: better,
   * the same or worse (Holm p < {@link #ALPHA}, direction from the signed ranks), or too few runs
   * (fewer than {@link Statistics#MIN_PAIRS} runs whose gap is not 0). The cost gap is not tested:
   * it follows the shape of each base's front.
   */
  public static Table gapTests(final StudyRows rows) {
    final Table table =
        new Table(
            List.of(
                "benchmark", "T", "E", "competitor", "label", "with_gap", "differing",
                "without_gap", "mean_gap", "median_gap", "above", "below", "statistic", "p",
                "p_holm", "outcome"));
    byBenchmark(rows)
        .forEach(
            (benchmark, ofBenchmark) -> {
              final Map<Integer, Map<String, Double>> gaps = pivot(ofBenchmark, "gap");
              final List<Map<String, Object>> block = new ArrayList<>();
              final List<Double> directions = new ArrayList<>();
              for (final String name : Names.gapCompetitors()) {
                final double[] values =
                    gaps.values().stream()
                        .mapToDouble(run -> cell(run, name))
                        .filter(gap -> !Double.isNaN(gap))
                        .toArray();
                final Statistics.SignedRank test =
                    Statistics.signedRank(values, new double[values.length]);
                final Map<String, Object> cells = new LinkedHashMap<>();
                cells.put("benchmark", benchmark);
                cells.put("T", ofBenchmark.get(0).t());
                cells.put("E", ofBenchmark.get(0).e());
                cells.put("competitor", name);
                cells.put("label", Names.competitorLabel(name));
                cells.put("with_gap", values.length);
                cells.put("differing", test.differing());
                cells.put("without_gap", gaps.size() - values.length);
                cells.put("mean_gap", Statistics.mean(values));
                cells.put("median_gap", Statistics.median(values));
                cells.put("above", share(values, gap -> gap > 0));
                cells.put("below", share(values, gap -> gap < 0));
                cells.put("statistic", test.statistic());
                cells.put("p", test.p());
                block.add(cells);
                directions.add(Statistics.direction(values));
              }
              final double[] adjusted =
                  Statistics.holm(values(block, cells -> (Double) cells.get("p")));
              for (int i = 0; i < block.size(); i++) {
                block.get(i).put("p_holm", adjusted[i]);
                block.get(i).put("outcome", gapOutcome(adjusted[i], directions.get(i)));
                table.add(block.get(i));
              }
            });
    return table;
  }

  private static double share(final double[] values, final DoublePredicate test) {
    return values.length == 0
        ? Double.NaN
        : Arrays.stream(values).filter(test).count() / (double) values.length;
  }

  private static String gapOutcome(final double pHolm, final double direction) {
    if (Double.isNaN(pHolm)) {
      return "too few runs";
    }
    if (pHolm >= ALPHA || direction == 0) {
      return "same";
    }
    return direction > 0 ? "better" : "worse";
  }

  /**
   * Per analogy and regression competitor: the benchmark instances tested, the runs with a gap,
   * and in how many instances it met more often than the matched constant, as often or less often,
   * or was untested.
   */
  public static Table gapSummary(final Table tests) {
    final List<String> columns =
        new ArrayList<>(List.of("competitor", "label", "benchmarks", "with_gap"));
    columns.addAll(GAP_OUTCOMES);
    return countOutcomes(tests, List.of("competitor"), GAP_OUTCOMES, "label", "with_gap", columns);
  }

  /**
   * The constant's exact curve, pooled like the competitors: per factor, the runs, the mean met
   * share and the median promise sizes over the runs with an ok constant.
   */
  public static Table constantCurve(final StudyRows rows) {
    final Table table =
        new Table(
            List.of("factor", "runs", "met", "promised_duration_median", "promised_cost_median"));
    final Map<Double, List<StudyRows.CurveRow>> byFactor = new TreeMap<>();
    rows.constantCurve()
        .forEach(row -> byFactor.computeIfAbsent(row.factor(), k -> new ArrayList<>()).add(row));
    byFactor.forEach(
        (factor, points) -> {
          final Map<String, Object> cells = new LinkedHashMap<>();
          cells.put("factor", factor);
          cells.put("runs", points.size());
          cells.put("met", Statistics.mean(values(points, StudyRows.CurveRow::met)));
          cells.put(
              "promised_duration_median",
              Statistics.median(values(points, StudyRows.CurveRow::promisedDuration)));
          cells.put(
              "promised_cost_median",
              Statistics.median(values(points, StudyRows.CurveRow::promisedCost)));
          table.add(cells);
        });
    return table;
  }
}
