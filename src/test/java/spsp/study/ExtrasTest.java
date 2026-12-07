package spsp.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static spsp.study.HandMadeRecords.oracle;
import static spsp.study.HandMadeRecords.p90Record;
import static spsp.study.HandMadeRecords.planRecord;
import static spsp.study.HandMadeRecords.same;
import static spsp.study.HandMadeRecords.times;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import spsp.study.StudySummary.Competitor;

/**
 * The extras: judged like the competitors from the stored records and the run's study
 * summary, but kept out of the summary and its comparisons, at the run level.
 */
class ExtrasTest {

  private static final double TOLERANCE = 1e-12;

  /** The same hand-picked ladder for every base, so a competitor's promise is easy to work out. */
  private static Map<String, Map<String, Double>> ladder() {
    final Map<String, Map<String, Double>> factors = new LinkedHashMap<>();
    for (final String base : StudySummary.BASES.keySet()) {
      final Map<String, Double> rungs = new LinkedHashMap<>();
      rungs.put("mean", 1.0);
      rungs.put("p75", 1.5);
      rungs.put("p80", 2.0);
      rungs.put("p90", 3.0);
      factors.put(base, rungs);
    }
    return factors;
  }

  private static Map<String, RunRecord> run(final RunRecord... records) {
    return HandMadeRecords.run(records);
  }

  private static Map<String, StudyJudging.Extra> extras(final Map<String, RunRecord> records) {
    return StudyJudging.extras(records, StudyJudging.summarise(records, ladder()));
  }

  /**
   * gap_runs of the Python tests: factor-1 plans (cost, duration): the constant and the analogy
   * promise (10, 10) twice and realise (12, 12) and (18, 18); the regression promises (6, 8) twice
   * and realises (9, 15). The run's shortest realised values are cost 9 and duration 12.
   */
  private static Map<String, RunRecord> gapRun(final RunRecord... more) {
    final Map<String, RunRecord> records =
        run(
            planRecord("constant", same(10, 2), new double[][] {{12, 12}, {18, 18}}),
            planRecord("analogy", same(10, 2), new double[][] {{12, 12}, {18, 18}}),
            planRecord("regression", times(2, 6, 8), times(2, 9, 15)));
    for (final RunRecord record : more) {
      records.put(record.approach(), record);
    }
    return records;
  }

  @Test
  void eachExtraGetsItsGapsAgainstTheMatchedConstant() {
    final Map<String, StudyJudging.Extra> extras =
        extras(gapRun(p90Record("probabilistic", same(15, 1), same(15, 1))));

    assertEquals(List.of("regression-uncalibrated", "probabilistic"), List.copyOf(extras.keySet()));
    // the probabilistic extra promises (15, 15) and meets it; the matched constant (factor 1.5)
    // meets one plan of two: gap +0.5, cost gap 0
    final Competitor probabilistic = extras.get("probabilistic").judged();
    assertEquals(1.0, probabilistic.met(), TOLERANCE);
    assertEquals(1.5, probabilistic.matchedFactor(), TOLERANCE);
    assertEquals(0.5, probabilistic.gap(), TOLERANCE);
    assertEquals(0.0, probabilistic.costGap(), TOLERANCE);
    assertEquals(15 / 9.0, probabilistic.promisedCost(), TOLERANCE);
    assertTrue(Double.isNaN(probabilistic.factor()));
    // the uncalibrated regression is its plans at factor 1: (6, 8) against a realised (9, 15),
    // never met; the matched constant (factor 0.8) promises 8 and meets neither: gap 0, cost gap
    // (6 - 8) / 9
    final Competitor uncalibrated = extras.get("regression-uncalibrated").judged();
    assertEquals(1.0, uncalibrated.factor());
    assertEquals(0.0, uncalibrated.met(), TOLERANCE);
    assertEquals(0.8, uncalibrated.matchedFactor(), TOLERANCE);
    assertEquals(0.0, uncalibrated.gap(), TOLERANCE);
    assertEquals(-2 / 9.0, uncalibrated.costGap(), TOLERANCE);
    assertEquals(8 / 12.0, uncalibrated.promisedDuration(), TOLERANCE);
    assertEquals(15 / 8.0, uncalibrated.realisedOverPromisedDuration(), TOLERANCE);
  }

  @Test
  void anExtraIsOnTheFrontWhenNoCompetitorDominatesItWithoutChangingTheirs() {
    // every plan meets its promise at every rung and the constant promises least of the bases
    // (8 against 10), so the constant at the mean rung is alone on the competitors' front; the
    // probabilistic extra promises 7: on the front, without pushing the constant off it
    final Map<String, RunRecord> records =
        run(
            planRecord("constant", same(8, 1), same(5, 1)),
            planRecord("analogy", same(10, 1), same(5, 1)),
            planRecord("regression", same(10, 1), same(5, 1)),
            p90Record("probabilistic", same(7, 1), same(5, 1)));
    final StudySummary summary = StudyJudging.summarise(records, ladder());

    final Map<String, StudyJudging.Extra> extras = StudyJudging.extras(records, summary);

    assertEquals(List.of("constant-mean"), summary.front());
    assertTrue(extras.get("probabilistic").judged().onFront());
    // the uncalibrated regression is the regression's mean rung: dominated by the constant's
    assertFalse(extras.get("regression-uncalibrated").judged().onFront());
  }

  @Test
  void anExtraWithoutARecordIsLeftOutAndAFailedOneIsReportedUnjudged() {
    final Map<String, StudyJudging.Extra> extras =
        extras(gapRun(HandMadeRecords.failed("probabilistic")));

    final StudyJudging.Extra failed = extras.get("probabilistic");
    assertEquals(RunRecord.FAILED, failed.judged().status());
    assertFalse(failed.judged().isJudged());
    assertFalse(failed.judged().onFront());
    assertTrue(Double.isNaN(failed.judged().gap()));
    assertTrue(Double.isNaN(failed.promiseAgainstCeiling()));

    final Map<String, RunRecord> withoutRegression = gapRun();
    withoutRegression.remove("regression");
    assertEquals(List.of(), List.copyOf(extras(withoutRegression).keySet()));
  }

  @Test
  void anExtrasPromiseAgainstTheCeilingNeedsAnOkOracle() {
    final RunRecord probabilistic = p90Record("probabilistic", same(15, 1), same(15, 1));

    final Map<String, StudyJudging.Extra> withOracle =
        extras(gapRun(probabilistic, oracle(new double[][] {{3, 5}, {6, 4}})));
    final Map<String, StudyJudging.Extra> without = extras(gapRun(probabilistic));

    // its median promised duration 15 over the oracle's shortest duration 4
    assertEquals(15 / 4.0, withOracle.get("probabilistic").promiseAgainstCeiling(), TOLERANCE);
    assertEquals(8 / 4.0, withOracle.get("regression-uncalibrated").promiseAgainstCeiling());
    assertTrue(Double.isNaN(without.get("probabilistic").promiseAgainstCeiling()));
    // the oracle changes nothing else
    assertEquals(without.get("probabilistic").judged(), withOracle.get("probabilistic").judged());
  }

  @Test
  void withoutAJudgedConstantAnExtraHasNoGap() {
    final Map<String, RunRecord> records =
        run(
            HandMadeRecords.failed("constant"),
            planRecord("regression", times(2, 6, 8), times(2, 9, 15)));

    final Competitor uncalibrated = extras(records).get("regression-uncalibrated").judged();

    assertTrue(uncalibrated.isJudged());
    assertTrue(Double.isNaN(uncalibrated.gap()));
    assertTrue(Double.isNaN(uncalibrated.costGap()));
    assertTrue(Double.isNaN(uncalibrated.matchedFactor()));
  }
}
