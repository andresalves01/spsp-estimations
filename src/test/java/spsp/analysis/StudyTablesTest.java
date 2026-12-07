package spsp.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static spsp.analysis.StudyFixture.BENCH;
import static spsp.analysis.StudyFixture.everyBase;
import static spsp.analysis.StudyFixture.front;
import static spsp.analysis.StudyFixture.points;
import static spsp.analysis.StudyFixture.same;
import static spsp.analysis.StudyFixture.with;
import static spsp.analysis.StudyFixture.writeRun;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;
import spsp.study.StudyJudging;
import spsp.study.StudySummary;

/**
 * The study's tables from hand-made records and their study summaries, with the numbers worked out
 * by hand.
 */
class StudyTablesTest {

  private static final double EPS = 1e-12;

  @TempDir Path results;

  private RecordsStore store() {
    return new RecordsStore(results);
  }

  @Test
  void aCompetitorsMetShareIsTheMeanOverRunsOfTheShareOfItsPlansWhosePromiseIsMet() {
    // regression plans promise 10 at factor 1, so 20 at P80: run 0 meets one of its two plans (15
    // yes, 25 no), run 1 both
    writeRun(store(), BENCH, 0,
        with(everyBase(), "regression", front(same(10, 2), points(15, 15, 25, 25))));
    writeRun(store(), BENCH, 1,
        with(everyBase(), "regression", front(same(10, 2), points(15, 15, 15, 15))));

    final Table table = StudyTables.competitors(StudyRows.collect(store()), false);

    final Table.Row row = table.row("competitor", "regression-p80");
    assertEquals(0.75, row.number("met"), EPS);
    assertEquals("Regression · P80", row.text("label"));
    assertEquals(2, row.integer("runs"));
  }

  @Test
  void theFrontShareCountsTheRunsOnTheThreeFactorFrontWithAFailedBaseOffIt() {
    // run 0: every plan meets its promise at every rung and the constant promises least (8 against
    // 10), so the constant at the mean rung is alone on the front; run 1: the constant failed, so
    // its competitors are off it. The probabilistic extra promises 7 in run 0: on the front,
    // without pushing the constant off it.
    writeRun(store(), BENCH, 0,
        with(everyBase(), "constant", front(same(8), same(5)),
            "probabilistic", front(same(7), same(5))));
    writeRun(store(), BENCH, 1, with(everyBase(), "constant", StudyFixture.FAILED));

    final Table table = StudyTables.competitors(StudyRows.collect(store()), false);

    assertEquals(0.5, table.row("competitor", "constant-mean").number("on_front"), EPS);
    assertEquals(2, table.row("competitor", "constant-mean").integer("runs"));
    assertEquals(1, table.row("competitor", "constant-mean").integer("failed"));
    assertEquals(0.5, table.row("competitor", "analogy-mean").number("on_front"), EPS);
    assertEquals(0.0, table.row("competitor", "analogy-p90").number("on_front"), EPS);
    assertEquals(1.0, table.row("competitor", "probabilistic").number("on_front"), EPS);
    assertTrue(table.row("competitor", "probabilistic").flag("extra"));
  }

  private static Table.Row comparison(
      final Table tests, final String metric, final String rung, final String base) {
    final List<Table.Row> rows =
        tests.rows().stream()
            .filter(
                row ->
                    row.get("metric").equals(metric)
                        && row.get("rung").equals(rung)
                        && row.get("base").equals(base))
            .toList();
    assertEquals(1, rows.size());
    return rows.get(0);
  }

  @Test
  void aBaseGuessThatMeetsMoreAndPromisesLessInEveryRunIsBetterThanTheConstant() {
    // 10 runs. At P80 the regression promises 8 x 2 = 16 against a realised 15 (met) and the
    // constant 10 x 2 = 20 against 25 (not met): the regression better in every pair, so A12 = 1
    // and the exact two-sided p is 2 / 2^10. Every other comparison of met share has only zero
    // differences, so it is not tested, and Holm leaves that p as it is. Its promised duration
    // (16 / 15) is also always below the constant's (20 / 15): lower is better.
    for (int run = 0; run < 10; run++) {
      final Map<String, StudyFixture.Plans> fronts = new LinkedHashMap<>();
      fronts.put("constant", front(same(10), same(25)));
      fronts.put("analogy", front(same(10), same(25)));
      fronts.put("regression", front(same(8), same(15)));
      writeRun(store(), BENCH, run, fronts);
    }

    final Table tests = StudyTables.pairedTests(StudyRows.collect(store()));

    final Table.Row met = comparison(tests, "met", "p80", "regression");
    assertEquals("constant", met.text("reference"));
    assertEquals(1.0, met.number("a12"), 0.0);
    assertEquals(10, met.integer("pairs"));
    assertEquals(0, met.integer("dropped"));
    assertEquals(2 / Math.pow(2, 10), met.number("p"), EPS);
    assertEquals(2 / Math.pow(2, 10), met.number("p_holm"), EPS);
    assertEquals("better", met.text("outcome"));
    assertEquals("too few pairs", comparison(tests, "met", "p80", "analogy").text("outcome"));
    final Table.Row duration = comparison(tests, "promised_duration", "p80", "regression");
    assertEquals(1.0, duration.number("a12"), 0.0);
    assertEquals("better", duration.text("outcome"));
  }

  /**
   * {@code runs} runs. Factor-1 plans (cost, duration): the constant and the analogy promise (10,
   * 10) twice and realise (12, 12) and (18, 18); the regression promises (6, 8) twice and realises
   * (9, 15). The run's shortest realised values are cost 9 and duration 12. At factor k the
   * regression promises duration 8k, so the matched constant is scaled by 0.8k:
   *
   * <ul>
   *   <li>mean (k = 1): the constant promises 8 and meets neither plan, the regression neither:
   *       gap 0;
   *   <li>P75 (1.5): the constant promises 12 and meets one plan of two, the regression none: gap
   *       -0.5;
   *   <li>P80 (2): the constant promises 16 and meets one, the regression both (16 >= 15, 12 >=
   *       9): gap +0.5;
   *   <li>P90 (3): both meet everything: gap 0.
   * </ul>
   *
   * The regression's cost gap is (6k - 8k) / 9 = -2k / 9 at every rung. The analogy is the
   * constant: gaps 0. The probabilistic extra promises (15, 15) and meets it; the matched constant
   * (factor 1.5) meets one plan of two: gap +0.5, cost gap 0. {@code also}: more approach and
   * front pairs to store in every run.
   */
  private void gapRuns(final RecordsStore store, final int runs, final Object... also) {
    for (int run = 0; run < runs; run++) {
      final StudyFixture.Plans constant = front(same(10, 2), points(12, 12, 18, 18));
      final Map<String, StudyFixture.Plans> fronts = new LinkedHashMap<>();
      fronts.put("constant", constant);
      fronts.put("analogy", constant);
      fronts.put("regression", front(points(6, 8, 6, 8), points(9, 15, 9, 15)));
      fronts.put("probabilistic", front(same(15), same(15)));
      writeRun(store, BENCH, run, with(fronts, also));
    }
  }

  @Test
  void theGapTableGivesEachCompetitorsGapsAgainstTheMatchedConstant() {
    gapRuns(store(), 2);

    final Table table = StudyTables.gap(StudyRows.collect(store()));

    assertTrue(table.rows("competitor", "constant-mean").isEmpty());
    assertEquals(2, table.row("competitor", "regression-p75").integer("runs"));
    assertEquals(2, table.row("competitor", "regression-p75").integer("with_gap"));
    final Map<String, double[]> expected = new LinkedHashMap<>();
    expected.put("mean", new double[] {0.0, 1.0});
    expected.put("p75", new double[] {-0.5, 1.5});
    expected.put("p80", new double[] {0.5, 2.0});
    expected.put("p90", new double[] {0.0, 3.0});
    expected.forEach(
        (rung, gapAndFactor) -> {
          final Table.Row row = table.row("competitor", "regression-" + rung);
          final double k = gapAndFactor[1];
          assertEquals(gapAndFactor[0], row.number("gap_median"), EPS, rung);
          assertEquals(0.8 * k, row.number("matched_factor_median"), EPS, rung);
          assertEquals(-2 * k / 9, row.number("cost_gap_median"), EPS, rung);
        });
    assertEquals(0.0, table.row("competitor", "analogy-p80").number("gap_median"), EPS);
    assertEquals(0.0, table.row("competitor", "analogy-p80").number("cost_gap_p75"), EPS);
    assertEquals(0.5, table.row("competitor", "probabilistic").number("gap_median"), EPS);
    assertEquals(0.0, table.row("competitor", "probabilistic").number("cost_gap_median"), EPS);
    assertEquals("Regression · P75", table.row("competitor", "regression-p75").text("label"));
  }

  @Test
  void aMetShareGapInEveryRunIsTestedWithHolmOverTheCompetitorsTested() {
    // 10 runs of gapRuns: regression P75 is -0.5 and P80 +0.5 in every run, each with exact
    // two-sided p = 2 / 2^10; Holm over those two gives 4 / 2^10 to both. The other six have gap 0
    // in every run: not tested. The cost gap, below 0 for the regression in every run, is not
    // tested.
    gapRuns(store(), 10);

    final Table tests = StudyTables.gapTests(StudyRows.collect(store()));

    assertEquals(Names.gapCompetitors(), tests.column("competitor"));
    assertEquals(
        List.of(
            "analogy-mean", "analogy-p75", "analogy-p80", "analogy-p90", "regression-mean",
            "regression-p75", "regression-p80", "regression-p90"),
        Names.gapCompetitors());
    final Table.Row p75 = tests.row("competitor", "regression-p75");
    assertEquals(10, p75.integer("with_gap"));
    assertEquals(10, p75.integer("differing"));
    assertEquals(0, p75.integer("without_gap"));
    assertEquals(-0.5, p75.number("mean_gap"), EPS);
    assertEquals(0.0, p75.number("above"), 0.0);
    assertEquals(1.0, p75.number("below"), 0.0);
    assertEquals(2 / Math.pow(2, 10), p75.number("p"), EPS);
    assertEquals(4 / Math.pow(2, 10), p75.number("p_holm"), EPS);
    assertEquals("worse", p75.text("outcome"));
    assertEquals("better", tests.row("competitor", "regression-p80").text("outcome"));
    assertEquals(10, tests.row("competitor", "regression-mean").integer("with_gap"));
    assertEquals("too few runs", tests.row("competitor", "regression-mean").text("outcome"));
    assertEquals(0, tests.row("competitor", "analogy-p80").integer("differing"));
    assertEquals("too few runs", tests.row("competitor", "analogy-p80").text("outcome"));
    assertTrue(Double.isNaN(tests.row("competitor", "analogy-p80").number("p")));
    assertTrue(!tests.columns().contains("a12") && !tests.columns().contains("metric"));
  }

  @Test
  void theConstantsCurveIsTheConstantAtEveryFactorPooledLikeTheCompetitors() {
    // gapRuns: the constant promises (10, 10) twice and realises (12, 12) and (18, 18); shortest
    // cost 9, duration 12
    gapRuns(store(), 2);

    final Table curve = StudyTables.constantCurve(StudyRows.collect(store()));

    assertEquals(
        List.of("factor", "runs", "met", "promised_duration_median", "promised_cost_median"),
        curve.columns());
    assertEquals(0.5, curve.rows().get(0).number("factor"), 0.0);
    assertEquals(4.5, curve.rows().get(curve.size() - 1).number("factor"), 0.0);
    assertEquals(201, curve.size());
    assertEquals(0.0, curve.row("factor", 1.0).number("met"), 0.0);
    assertEquals(0.5, curve.row("factor", 1.2).number("met"), 0.0);
    assertEquals(1.0, curve.row("factor", 1.8).number("met"), 0.0);
    assertEquals(12.0 / 12, curve.row("factor", 1.2).number("promised_duration_median"), EPS);
    assertEquals(12.0 / 9, curve.row("factor", 1.2).number("promised_cost_median"), EPS);
    assertTrue(curve.column("runs").stream().allMatch(runs -> runs.equals(2)));
  }

  /**
   * Study rows whose competitors' met-share gaps are given by hand: benchmark to competitor to
   * per-run gaps (null: no gap in that run). Every competitor not given has gap 0 in each run.
   */
  private static StudyRows gaps(final Map<String, Map<String, Double[]>> byBenchmark) {
    final List<StudyRows.CompetitorRow> rows = new ArrayList<>();
    byBenchmark.forEach(
        (benchmark, given) -> {
          final int runs =
              given.values().stream().mapToInt(values -> values.length).max().orElse(0);
          for (final String name : StudySummary.COMPETITORS) {
            final String[] parts = name.split("-");
            final Double[] zeros = new Double[runs];
            Arrays.fill(zeros, 0.0);
            final Double[] values = given.getOrDefault(name, zeros);
            for (int run = 0; run < values.length; run++) {
              final double gap = values[run] == null ? Double.NaN : values[run];
              rows.add(
                  new StudyRows.CompetitorRow(
                      benchmark, 10, 5, run, name, false, parts[0], parts[1], Double.NaN, "ok",
                      Double.NaN, Double.NaN, Double.NaN, Double.NaN, false, Double.NaN, gap,
                      Double.NaN, Double.NaN, "p"));
            }
          }
        });
    return new StudyRows(rows, List.of(), Map.of(), List.of(), List.of());
  }

  private static Double[] repeat(final double value, final int times) {
    final Double[] values = new Double[times];
    Arrays.fill(values, value);
    return values;
  }

  private static Double[] concat(final Double[]... parts) {
    return Arrays.stream(parts)
        .flatMap(Arrays::stream)
        .toArray(Double[]::new);
  }

  @Test
  void theGapTestReportsTheMeanGapAndTheSharesOfRunsAboveAndBelow0() {
    // 10 runs: regression P80 meets 0.1 more than the matched constant in 7, 0.05 less in 2 and
    // as much in 1. The test uses the 9 that differ: signed ranks 3..9 above against 1.5 + 1.5
    // below, so the regression is better.
    final Table tests =
        StudyTables.gapTests(
            gaps(
                Map.of(
                    BENCH,
                    Map.of(
                        "regression-p80",
                        concat(repeat(0.1, 7), repeat(-0.05, 2), repeat(0.0, 1))))));

    final Table.Row row = tests.row("competitor", "regression-p80");
    assertEquals(10, row.integer("with_gap"));
    assertEquals(9, row.integer("differing"));
    assertEquals(0.06, row.number("mean_gap"), EPS);
    assertEquals(0.7, row.number("above"), EPS);
    assertEquals(0.2, row.number("below"), EPS);
    assertTrue(row.number("p_holm") < 0.05);
    assertEquals("better", row.text("outcome"));
  }

  @Test
  void theGapSummaryCountsBenchmarkInstancesBetterTheSameWorseOrUntested() {
    final Map<String, Map<String, Double[]>> given = new LinkedHashMap<>();
    given.put("inst10-5-10-5", Map.of("regression-p80", repeat(0.1, 8)));
    given.put("inst10-5-10-7", Map.of("regression-p80", repeat(-0.1, 8)));
    given.put(
        "inst10-10-10-5",
        Map.of("regression-p80", concat(repeat(0.1, 1), repeat(-0.1, 1), repeat(0.1, 1),
            repeat(-0.1, 1), repeat(0.1, 1), repeat(-0.1, 1), repeat(0.1, 1), repeat(-0.1, 1))));
    given.put("inst10-10-10-7", Map.of("regression-p80", concat(repeat(0.1, 3), repeat(0.0, 5))));

    final Table summary = StudyTables.gapSummary(StudyTables.gapTests(gaps(given)));

    final Table.Row row = summary.row("competitor", "regression-p80");
    assertEquals(4, row.integer("benchmarks"));
    assertEquals(1, row.integer("better"));
    assertEquals(1, row.integer("same"));
    assertEquals(1, row.integer("worse"));
    assertEquals(1, row.integer("too few runs"));
    assertEquals("Regression · P80", row.text("label"));
    assertEquals(
        List.of(
            "competitor", "label", "benchmarks", "with_gap", "better", "same", "worse",
            "too few runs"),
        summary.columns());
  }

  @Test
  void fewerThanSixDifferingRunsGiveNoTestAndTheOutcomeTooFewRuns() {
    // 5 runs with a gap above 0 and 3 with gap 0: 5 differ, one short of a test
    final Table tests =
        StudyTables.gapTests(
            gaps(Map.of(BENCH, Map.of("regression-p80", concat(repeat(0.1, 5), repeat(0.0, 3))))));

    final Table.Row row = tests.row("competitor", "regression-p80");
    assertEquals(5, row.integer("differing"));
    assertTrue(Double.isNaN(row.number("p")) && Double.isNaN(row.number("p_holm")));
    assertTrue(Double.isNaN(row.number("statistic")));
    assertEquals("too few runs", row.text("outcome"));
  }

  @Test
  void theHypervolumeReferenceFrontIsTheUnionOfTheThreeBasesOnly() {
    // every base realises (15, 15): their union is that one point, so each base has ratio 1. The
    // probabilistic extra realises (10, 10), beyond the bases' union; it is measured against the
    // same reference, so it alone exceeds 1 and the bases' ratios do not move.
    for (int run = 0; run < 2; run++) {
      writeRun(store(), BENCH, run,
          with(everyBase(10, 15), "probabilistic", front(same(15), same(10))));
    }

    final Table table = StudyTables.hypervolume(StudyRows.collect(store()));

    assertEquals(
        List.of("constant", "analogy", "regression", "probabilistic"), table.column("schedule"));
    for (final String base : StudySummary.BASES.keySet()) {
      assertEquals(1.0, table.row("schedule", base).number("hypervolume_median"), EPS);
    }
    assertTrue(table.row("schedule", "probabilistic").number("hypervolume_median") > 1);
    assertTrue(table.row("schedule", "probabilistic").flag("extra"));
    assertEquals("Probabilistic (extra)", table.row("schedule", "probabilistic").text("label"));
  }

  /** The rows of a table without the columns that only an oracle fills. */
  private static List<Map<String, Object>> existing(final Table table) {
    final List<Map<String, Object>> rows = new ArrayList<>();
    for (final Table.Row row : table.rows()) {
      final Map<String, Object> cells = new LinkedHashMap<>();
      for (final String column : table.columns()) {
        if (!column.contains("promise_against_ceiling") && !column.equals("with_oracle")) {
          cells.put(column, row.get(column));
        }
      }
      rows.add(cells);
    }
    return rows;
  }

  private static List<StudyRows.CompetitorRow> withoutCeiling(final StudyRows rows) {
    return rows.competitors().stream()
        .map(
            r ->
                new StudyRows.CompetitorRow(
                    r.benchmark(), r.t(), r.e(), r.run(), r.competitor(), r.extra(), r.base(),
                    r.rung(), r.factor(), r.status(), r.met(), r.promisedDuration(),
                    r.promisedCost(), r.realisedOverPromisedDuration(), r.onFront(),
                    r.matchedFactor(), r.gap(), r.costGap(), Double.NaN, r.sourceProject()))
        .toList();
  }

  @Test
  void anOracleRecordLeavesTheStudySummariesAndTablesUnchanged() {
    // the oracle is a ceiling, not a competitor: its far better front (realised 1)
    // joins no ladder, no front, no matched constant and no hypervolume reference
    final RecordsStore without = new RecordsStore(results.resolve("without"));
    final RecordsStore withOracle = new RecordsStore(results.resolve("with"));
    gapRuns(without, 6);
    gapRuns(withOracle, 6, "oracle", front(same(1), same(1)));
    final StudyRows before = StudyRows.collect(without);
    final StudyRows after = StudyRows.collect(withOracle);

    assertEquals(withoutCeiling(before), withoutCeiling(after));
    assertEquals(before.hypervolume(), after.hypervolume());
    assertTrue(
        after.competitors().stream().noneMatch(r -> Double.isNaN(r.promiseAgainstCeiling())));
    assertTrue(after.competitors().stream().noneMatch(r -> r.competitor().equals("oracle")));
    assertTrue(after.hypervolume().stream().noneMatch(r -> r.schedule().equals("oracle")));
    after.summaries().forEach(
        (key, summary) -> {
          final StudySummary old = before.summaries().get(key);
          assertEquals(old.competitors(), summary.competitors());
          assertEquals(old.front(), summary.front());
          assertEquals(old.shortestRealised(), summary.shortestRealised());
        });
    assertEquals(
        existing(StudyTables.competitors(before, false)),
        existing(StudyTables.competitors(after, false)));
    assertEquals(existing(StudyTables.gap(before)), existing(StudyTables.gap(after)));
    assertEquals(
        existing(StudyTables.hypervolume(before)), existing(StudyTables.hypervolume(after)));
    assertEquals(
        existing(StudyTables.pairedTests(before)), existing(StudyTables.pairedTests(after)));
    assertEquals(existing(StudyTables.gapTests(before)), existing(StudyTables.gapTests(after)));
  }

  /**
   * Three runs in which every base realises (15, 15) on its one plan, promised 10 at factor 1. The
   * oracle realises (10, 10) in run 0 and (30, 30) in run 1, where every base beats it; run 2 has
   * no oracle record.
   */
  private void oracleRuns() {
    final double[] oracle = {10, 30, Double.NaN};
    for (int run = 0; run < 3; run++) {
      final Map<String, StudyFixture.Plans> fronts = everyBase(10, 15);
      if (!Double.isNaN(oracle[run])) {
        fronts.put("oracle", front(same(oracle[run]), same(oracle[run])));
      }
      writeRun(store(), BENCH, run, fronts);
    }
  }

  @Test
  void theRegretTableGivesEachBasesRegretOverTheRunsWithAnOracleAndCountsTheRunsBeatingIt() {
    oracleRuns();

    final Table table = StudyTables.regret(StudyRows.collect(store()));

    final Table.Row constant = table.row("base", "constant");
    assertEquals(2, constant.integer("runs"));
    assertEquals(1, constant.integer("without_oracle"));
    // duration and cost regret 15 / 10 = 1.5 in run 0 and 15 / 30 = 0.5 in run 1
    assertEquals(1.0, constant.number("duration_median"), EPS);
    assertEquals(0.75, constant.number("duration_p25"), EPS);
    assertEquals(1.25, constant.number("duration_p75"), EPS);
    assertEquals(1.0, constant.number("cost_median"), EPS);
    // hypervolume: run 0 normalises the base to (1, 1) and the oracle to (0, 0), run 1 the other
    // way round; with r = 100/99 the regret is 1 - (1/99)^2 / (100/99)^2 = 0.9999 and then
    // 1 - 100^2 = -9999
    assertEquals((0.9999 - 9999) / 2, constant.number("hypervolume_median"), 1e-9);
    assertEquals(1, constant.integer("beats_duration"));
    assertEquals(1, constant.integer("beats_cost"));
    assertEquals(1, constant.integer("beats_hypervolume"));
    assertEquals("Regression", table.row("base", "regression").text("label"));
  }

  @Test
  void theCompetitorsTableGivesThePromiseAgainstTheCeilingOverTheRunsWithAnOracle() {
    oracleRuns();

    final Table table = StudyTables.competitors(StudyRows.collect(store()), false);

    // the constant's mean rung promises 10: 10 / 10 in run 0 and 10 / 30 in run 1, none in run 2
    final Table.Row mean = table.row("competitor", "constant-mean");
    assertEquals(2.0 / 3, mean.number("promise_against_ceiling_median"), EPS);
    assertEquals(5.0 / 6, mean.number("promise_against_ceiling_p75"), EPS);
    assertEquals(2, mean.integer("with_oracle"));
    // P90 (factor 3) promises 30
    assertEquals(
        2.0,
        table.row("competitor", "constant-p90").number("promise_against_ceiling_median"),
        EPS);
    assertEquals(3, mean.integer("runs"));
  }

  @Test
  void theByProjectTableGivesEachCompetitorsMetSharePerSourceProject() {
    // gapRuns, source project "p": the regression meets none of its plans at the mean and P75,
    // both at P80 and P90; the constant one of two at P75 and P80
    gapRuns(store(), 2);

    final Table table = StudyTables.byProject(StudyRows.collect(store()));

    assertEquals(1, table.size());
    final Table.Row row = table.row("source_project", "p");
    assertEquals(1, row.integer("benchmarks"));
    assertEquals(2, row.integer("runs"));
    assertEquals(0.0, row.number("regression-p75"), EPS);
    assertEquals(1.0, row.number("regression-p80"), EPS);
    assertEquals(0.5, row.number("constant-p75"), EPS);
    final List<String> columns =
        new ArrayList<>(List.of("source_project", "benchmarks", "runs"));
    columns.addAll(StudySummary.COMPETITORS);
    assertEquals(columns, table.columns());
  }

  @Test
  void aRunsSourceProjectComesFromARecordThatBuiltItsInstance() {
    // the analogy, first in file-name order, ended in an exception before building its instance
    final RecordsStore store = store();
    writeRun(store, BENCH, 0, with(everyBase(), "analogy", StudyFixture.FAILED));
    final RunRecord r = StudyFixture.record(BENCH, 0, "analogy", StudyFixture.FAILED, 10, 5);
    store.write(
        new RunRecord(
            r.schema(), r.benchmark(), r.run(), r.approach(), r.status(),
            "IllegalStateException: broken", r.seeds(), r.nEvals(), r.timing(), r.codeVersion(),
            r.createdAt(), RunRecord.InstanceSummary.empty(), null, r.objectives(), r.front(),
            r.coverage(),
            new RunRecord.Failure("IllegalStateException", "broken", "trace")));
    store.write(
        StudyJudging.summarise(
            store.readRun(store.runDir(BENCH, 0)), StudyFixture.FACTORS));

    final StudyRows rows = StudyRows.collect(store);

    assertEquals(
        List.of("p"),
        rows.competitors().stream().map(StudyRows.CompetitorRow::sourceProject).distinct()
            .toList());
    assertEquals(1, StudyTables.byProject(rows).size());
  }

  @Test
  void aRunWithoutAStudySummaryIsRefused() throws IOException {
    writeRun(store(), BENCH, 0, everyBase());
    Files.delete(store().studySummaryPath(BENCH, 0));

    final IllegalStateException refused =
        assertThrows(
            IllegalStateException.class, () -> StudyRows.collect(store()));
    assertTrue(refused.getMessage().contains("summarise-study"));
  }

  @Test
  void aStudySummaryThatNoLongerMatchesItsRecordsIsRefused() {
    writeRun(store(), BENCH, 0, everyBase());
    // the analogy is run again after the summary was written, and fails
    store().write(
        StudyFixture.record(BENCH, 0, "analogy", StudyFixture.FAILED, 10, 5));

    final IllegalStateException refused =
        assertThrows(
            IllegalStateException.class, () -> StudyRows.collect(store()));
    assertTrue(refused.getMessage().contains("does not match the records"));
  }

  @Test
  void aStudySummaryOfAnOlderSchemaIsRefused() {
    writeRun(store(), BENCH, 0, everyBase());
    final StudySummary current =
        store().readStudySummary(store().runDir(BENCH, 0)).orElseThrow();
    store().write(
        new StudySummary(
            5, current.benchmark(), current.run(), current.seedRun(), current.nEvals(),
            current.objectives(), current.quantileMethod(), current.factors(), current.bases(),
            current.skipped(), current.shortestRealised(), current.competitors(), current.front(),
            current.oracle(), current.createdAt()));

    final IllegalStateException refused =
        assertThrows(
            IllegalStateException.class, () -> StudyRows.collect(store()));
    assertTrue(refused.getMessage().contains("older schema"));
  }
}
