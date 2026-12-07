package spsp.study;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static spsp.study.HandMadeRecords.factors;
import static spsp.study.HandMadeRecords.oracle;
import static spsp.study.HandMadeRecords.planRecord;
import static spsp.study.HandMadeRecords.run;
import static spsp.study.HandMadeRecords.times;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import spsp.study.StudySummary.Competitor;

/**
 * Judging a run from hand-made records (met share, promise sizes, front membership, the matched
 * constant's gaps, regret against the oracle).
 */
class StudyJudgingTest {

  private static final double TOLERANCE = 1e-12;

  @Test
  void aCompetitorsPromisesAreItsBasePlanValuesTimesItsFactor() {
    final RunRecord record =
        planRecord(
            "regression",
            new double[][] {{100, 10}, {80, 12}},
            new double[][] {{110, 11}, {90, 13}});

    final double[][] promises = StudyJudging.promises(record, 1.5);

    assertArrayEquals(new double[] {150, 15}, promises[0], TOLERANCE);
    assertArrayEquals(new double[] {120, 18}, promises[1], TOLERANCE);
  }

  @Test
  void aPromiseIsMetOnlyWhenBothRealisedValuesAreAtMostItEqualityIncluded() {
    final RunRecord constant =
        planRecord(
            "constant",
            times(4, 100, 10),
            new double[][] {
              {100, 10}, // equal on both: met
              {101, 9}, // over on cost
              {90, 11}, // over on duration
              {50, 5}
            });

    final StudySummary summary =
        StudyJudging.summarise(
            run(constant), factors("constant", "mean", 1.0, "constant", "p90", 1.1));

    assertEquals(0.5, summary.competitors().get("constant-mean").met());
    // promise (110, 11): the duration of 11 equals it
    assertEquals(1.0, summary.competitors().get("constant-p90").met());
  }

  @Test
  void promiseSizesAreMediansOverPlansDividedByTheRunsShortestRealisedValues() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                planRecord(
                    "constant",
                    new double[][] {{100, 10}, {120, 20}, {140, 30}},
                    new double[][] {{90, 12}, {100, 25}, {130, 40}}),
                planRecord("regression", new double[][] {{60, 8}}, new double[][] {{80, 6}})),
            factors("constant", "p90", 1.5, "regression", "mean", 1.0));

    // the run's shortest realised values, over every base's plans: cost 80 and duration 6, both
    // the regression's
    assertEquals(new StudySummary.Pair(80, 6), summary.shortestRealised());
    final Competitor constant = summary.competitors().get("constant-p90");
    // promises x 1.5: costs 150, 180, 210 and durations 15, 30, 45
    assertEquals(180 / 80.0, constant.promisedCost(), TOLERANCE);
    assertEquals(30 / 6.0, constant.promisedDuration(), TOLERANCE);
    assertEquals(25 / 30.0, constant.realisedOverPromisedDuration(), TOLERANCE);
    final Competitor regression = summary.competitors().get("regression-mean");
    assertEquals(60 / 80.0, regression.promisedCost(), TOLERANCE);
    assertEquals(8 / 6.0, regression.promisedDuration(), TOLERANCE);
  }

  @Test
  void aBaseWithoutRecordsInTheRunIsSkippedAndReported() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}})),
            factors("constant", "mean", 1.0, "analogy", "mean", 1.0));

    assertEquals(Set.of("constant-mean"), summary.competitors().keySet());
    assertEquals(Map.of("analogy", "no analogy record in this run"), summary.skipped());
    assertEquals(Set.of("constant"), summary.bases().keySet());
  }

  private static Set<String> onFront(final StudySummary summary) {
    final Set<String> names = new java.util.HashSet<>();
    summary.competitors().forEach((name, competitor) -> {
      if (competitor.onFront()) {
        names.add(name);
      }
    });
    return names;
  }

  @Test
  void aCompetitorWorseOnAllThreeFactorsIsOffTheFront() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                // met 1, promised cost 100 / 50 = 2, promised duration 10 / 5 = 2
                planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}}),
                // met 0, promised cost 4, promised duration 4
                planRecord("regression", new double[][] {{200, 20}}, new double[][] {{300, 30}})),
            factors("constant", "mean", 1.0, "regression", "mean", 1.0));

    assertEquals(Set.of("constant-mean"), onFront(summary));
    assertEquals(List.of("constant-mean"), summary.front());
  }

  @Test
  void aTradeOffPairAreBothOnTheFront() {
    // factor 1 promises less and misses; factor 2 promises twice as much and meets
    final StudySummary summary =
        StudyJudging.summarise(
            run(planRecord("constant", new double[][] {{100, 10}}, new double[][] {{150, 15}})),
            factors("constant", "mean", 1.0, "constant", "p90", 2.0));

    assertEquals(Set.of("constant-mean", "constant-p90"), onFront(summary));
  }

  @Test
  void equalCompetitorsAreBothOnTheFront() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                planRecord("constant", new double[][] {{100, 10}}, new double[][] {{90, 12}}),
                planRecord("regression", new double[][] {{100, 10}}, new double[][] {{90, 12}})),
            factors("constant", "mean", 1.0, "regression", "mean", 1.0));

    assertEquals(Set.of("constant-mean", "regression-mean"), onFront(summary));
  }

  @Test
  void meetingAsOftenWithALargerPromiseIsOffTheFront() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}})),
            factors("constant", "mean", 1.0, "constant", "p90", 2.0));

    assertEquals(Set.of("constant-mean"), onFront(summary));
  }

  @Test
  void aBaseThatFailedIsReportedOffTheFrontAndTheOthersAreStillJudged() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                planRecord("constant", new double[][] {{200, 20}}, new double[][] {{300, 30}}),
                HandMadeRecords.failed("regression")),
            factors("constant", "mean", 1.0, "regression", "mean", 1.0));

    final Competitor failed = summary.competitors().get("regression-mean");
    assertEquals(RunRecord.FAILED, failed.status());
    assertEquals(RunRecord.NO_FEASIBLE_PLAN, failed.reason());
    assertFalse(failed.isJudged());
    assertFalse(failed.onFront());
    assertEquals(RunRecord.OK, summary.competitors().get("constant-mean").status());
    assertEquals(new StudySummary.Pair(300, 30), summary.shortestRealised());
    assertEquals(List.of("constant-mean"), summary.front());
    assertEquals(RunRecord.FAILED, summary.bases().get("regression").status());
    assertEquals(0, summary.bases().get("regression").frontSize());
  }

  // --- the met-share gap against the matched constant -------------------------------------------

  @Test
  void theMatchedConstantIsTheConstantScaledToTheCompetitorsMedianPromisedDuration() {
    // the constant's plans promise durations 10 and 20 at factor 1 (median 15) and realise 12 and
    // 18; the competitor promises durations 12, 18 and 24: median 18, so the constant is scaled by
    // 18 / 15 = 1.2
    final StudyJudging.MatchedConstant matched =
        StudyJudging.matchedConstant(
            new double[][] {{110, 12}, {150, 18}},
            new double[][] {{100, 10}, {200, 20}},
            new double[][] {{50, 12}, {60, 18}, {70, 24}},
            new double[] {100, 6});

    assertEquals(1.2, matched.factor(), TOLERANCE);
    // scaled promises (120, 12) and (240, 24): the first plan meets (110 <= 120, 12 <= 12), the
    // second too
    assertEquals(1.0, matched.met(), TOLERANCE);
    // median promised cost 180 over the shortest realised cost 100; the promised duration
    // matches: 18 / 6
    assertEquals(1.8, matched.promisedCost(), TOLERANCE);
    assertEquals(3.0, matched.promisedDuration(), TOLERANCE);
  }

  @Test
  void theMatchedConstantExistsBeyondTheConstantsOwnRungs() {
    // a competitor promising four times the constant's factor-1 plan: the constant is scaled by 4,
    // no curve needed
    final StudyJudging.MatchedConstant matched =
        StudyJudging.matchedConstant(
            new double[][] {{30, 30}},
            new double[][] {{10, 10}},
            new double[][] {{1, 40}},
            new double[] {10, 10});

    assertEquals(4.0, matched.factor(), TOLERANCE);
    assertEquals(1.0, matched.met(), TOLERANCE);
  }

  @Test
  void eachJudgedCompetitorGetsItsMetShareAndCostGapsAgainstTheMatchedConstant() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                // the constant promises 10 at factor 1 and realises 5 on one plan, 15 on the other
                planRecord("constant", times(2, 100, 10), new double[][] {{50, 5}, {150, 15}}),
                // the regression promises duration 12 and cost 60 at factor 1 and realises
                // (50, 5) on both plans
                planRecord("regression", times(2, 60, 12), times(2, 50, 5))),
            factors(
                "constant", "mean", 1.0, "constant", "p90", 2.0,
                "regression", "mean", 1.0, "regression", "p90", 3.0));

    final Map<String, Competitor> competitors = summary.competitors();
    // the constant's own rungs match themselves
    for (final String rung : List.of("mean", "p90")) {
      assertEquals(0.0, competitors.get("constant-" + rung).gap(), TOLERANCE);
      assertEquals(0.0, competitors.get("constant-" + rung).costGap(), TOLERANCE);
    }
    // regression mean promises duration 12: the constant scaled by 1.2 promises (120, 12) and
    // meets one plan of two; the regression meets both. Costs over the shortest realised cost 50:
    // regression 60 / 50, constant 120 / 50
    final Competitor mean = competitors.get("regression-mean");
    assertEquals(0.5, mean.gap(), TOLERANCE);
    assertEquals(1.2, mean.matchedFactor(), TOLERANCE);
    assertEquals((60 - 120) / 50.0, mean.costGap(), TOLERANCE);
    // regression P90 promises 36, beyond the constant's P90 (20): the constant scaled by 3.6
    // meets both plans
    assertEquals(0.0, competitors.get("regression-p90").gap(), TOLERANCE);
    assertEquals((180 - 360) / 50.0, competitors.get("regression-p90").costGap(), TOLERANCE);
  }

  @Test
  void withoutAJudgedConstantThereIsNoGap() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                HandMadeRecords.failed("constant"),
                planRecord("regression", new double[][] {{120, 12}}, new double[][] {{50, 5}})),
            factors("constant", "mean", 1.0, "regression", "mean", 1.0));

    for (final String name : List.of("regression-mean", "constant-mean")) {
      final Competitor competitor = summary.competitors().get(name);
      assertTrue(Double.isNaN(competitor.gap()), name);
      assertTrue(Double.isNaN(competitor.costGap()), name);
      assertTrue(Double.isNaN(competitor.matchedFactor()), name);
    }
  }

  // --- regret against the oracle ---------------------------------------------------------------

  @Test
  void durationAndCostRegretAreEachBasesBestRealisedValueOverTheOraclesUnclipped() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                // oracle: lowest cost 60, shortest duration 5
                oracle(new double[][] {{60, 10}, {100, 5}}),
                // constant: lowest cost 90, shortest duration 10
                planRecord("constant", times(2, 1, 1), new double[][] {{90, 15}, {120, 10}}),
                // regression: a cheaper plan than any of the oracle's (NSGA-II is a heuristic),
                // kept below 1
                planRecord("regression", new double[][] {{1, 1}}, new double[][] {{54, 20}})),
            factors("constant", "mean", 1.0, "regression", "mean", 1.0));

    final Map<String, StudySummary.Regret> regret = summary.oracle().regret();
    assertEquals(2.0, regret.get("constant").duration(), TOLERANCE);
    assertEquals(1.5, regret.get("constant").cost(), TOLERANCE);
    assertEquals(4.0, regret.get("regression").duration(), TOLERANCE);
    assertEquals(0.9, regret.get("regression").cost(), TOLERANCE);
    assertNull(summary.oracle().skipped());
    assertEquals(RunRecord.OK, summary.oracle().status());
    assertEquals(new StudySummary.Pair(60, 5), summary.oracle().shortestRealised());
    // the oracle stays out of the run's shortest realised values
    assertEquals(new StudySummary.Pair(54, 10), summary.shortestRealised());
  }

  @Test
  void hypervolumeRegretNormalisesOverTheBasesAndTheOracleAndCanGoBelowZero() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                oracle(new double[][] {{10, 10}}),
                planRecord("constant", new double[][] {{1, 1}}, new double[][] {{20, 20}}),
                planRecord("regression", new double[][] {{1, 1}}, new double[][] {{5, 5}})),
            factors("constant", "mean", 1.0, "regression", "mean", 1.0));

    // min 5 and max 20 over the bases and the oracle, span 15, reference point
    // r = 1 + 1/99 = 100/99 (Ishibuchi et al. 2018). Normalised: regression (0, 0), oracle
    // (1/3, 1/3), constant (1, 1); each one-plan front's volume is (r - x)^2.
    final double r = 100 / 99.0;
    final double oracle = (r - 1 / 3.0) * (r - 1 / 3.0);
    final Map<String, StudySummary.Regret> regret = summary.oracle().regret();
    assertEquals(1 - (r - 1) * (r - 1) / oracle, regret.get("constant").hypervolume(), TOLERANCE);
    // the regression realised a better front than the oracle's: 1 - (300/201)^2 = -5511/4489,
    // reported unclipped
    assertEquals(-5511 / 4489.0, regret.get("regression").hypervolume(), TOLERANCE);
  }

  @Test
  void aRunWithoutAnOracleRecordSkipsRegretAndSaysSo() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}})),
            factors("constant", "mean", 1.0));

    assertEquals("no oracle record in this run", summary.oracle().skipped());
    assertNull(summary.oracle().status());
    assertEquals(Map.of(), summary.oracle().regret());
    assertEquals(Map.of(), summary.oracle().promiseAgainstCeiling());
  }

  @Test
  void anOkOracleRecordWithAnEmptyFrontSkipsRegretWithThatReason() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                oracle(new double[0][]),
                planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}})),
            factors("constant", "mean", 1.0));

    assertEquals(RunRecord.OK, summary.oracle().status());
    assertEquals("the oracle's front is empty", summary.oracle().skipped());
    assertEquals(Map.of(), summary.oracle().regret());
  }

  @Test
  void aFailedOracleSkipsRegretWithItsReason() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                HandMadeRecords.failed("oracle"),
                planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}})),
            factors("constant", "mean", 1.0));

    assertEquals(RunRecord.FAILED, summary.oracle().status());
    assertEquals(RunRecord.NO_FEASIBLE_PLAN, summary.oracle().reason());
    assertEquals(
        "the oracle failed: " + RunRecord.NO_FEASIBLE_PLAN, summary.oracle().skipped());
    assertNull(summary.oracle().shortestRealised());
  }

  @Test
  void aCompetitorsPromiseAgainstTheCeilingIsItsMedianPromisedDurationOverTheOraclesShortest() {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                oracle(new double[][] {{60, 4}, {40, 8}}),
                // promised durations 10, 20 and 30 at factor 1: median 20
                planRecord(
                    "regression",
                    new double[][] {{100, 10}, {90, 20}, {80, 30}},
                    times(3, 50, 5))),
            factors("regression", "mean", 1.0, "regression", "p90", 2.5));

    // over the oracle's shortest duration 4, not the bases' shortest realised (5)
    final Map<String, Double> ceiling = summary.oracle().promiseAgainstCeiling();
    assertEquals(Set.of("regression-mean", "regression-p90"), ceiling.keySet());
    assertEquals(20 / 4.0, ceiling.get("regression-mean"), TOLERANCE);
    assertEquals(50 / 4.0, ceiling.get("regression-p90"), TOLERANCE);
    assertEquals(
        20 / 5.0, summary.competitors().get("regression-mean").promisedDuration(), TOLERANCE);
  }

  /** The oracle is a ceiling, not a competitor: it changes only its own section. */
  @Test
  void anOracleRecordChangesNothingButTheOracleSection() {
    final Map<String, RunRecord> bases =
        run(
            planRecord("constant", times(2, 10, 10), new double[][] {{12, 12}, {18, 18}}),
            planRecord("analogy", times(2, 10, 10), new double[][] {{12, 12}, {18, 18}}),
            planRecord("regression", times(2, 6, 8), times(2, 9, 15)));
    final Map<String, RunRecord> withOracle = new java.util.LinkedHashMap<>(bases);
    // a far better front than any base's
    withOracle.put("oracle", oracle(new double[][] {{1, 1}}));
    final Map<String, Map<String, Double>> factors = new java.util.LinkedHashMap<>();
    for (final String base : StudySummary.BASES.keySet()) {
      factors.put(base, Map.of("mean", 1.0, "p75", 1.5, "p80", 2.0, "p90", 3.0));
    }

    final StudySummary before = StudyJudging.summarise(bases, factors);
    final StudySummary after = StudyJudging.summarise(withOracle, factors);

    assertEquals(before.competitors(), after.competitors());
    assertEquals(before.front(), after.front());
    assertEquals(before.shortestRealised(), after.shortestRealised());
    assertEquals(before.bases(), after.bases());
    assertEquals(before.skipped(), after.skipped());
    assertEquals(before.factors(), after.factors());
    assertEquals(12, after.oracle().promiseAgainstCeiling().size());
    assertEquals(Set.of("constant", "analogy", "regression"), after.oracle().regret().keySet());
  }

  // --- the summary as a whole ------------------------------------------------------------------

  @Test
  void theSummaryCarriesTheRunTheFactorsAndTheSchema() {
    final Map<String, Map<String, Double>> factors = factors("constant", "mean", 1.25);

    final StudySummary summary =
        StudyJudging.summarise(
            run(planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}})),
            factors);

    assertEquals(StudySummary.SCHEMA, summary.schema());
    assertEquals("tiny", summary.benchmark());
    assertEquals(0, summary.run());
    assertEquals(1, summary.seedRun());
    assertEquals(100, summary.nEvals());
    assertEquals(List.of("cost", "duration"), summary.objectives());
    assertEquals("linear", summary.quantileMethod());
    assertEquals(factors, summary.factors());
    assertEquals(
        new StudySummary.BaseStatus("constant", RunRecord.OK, null, 1),
        summary.bases().get("constant"));
    // ISO 8601 with offset, to the second
    assertTrue(summary.createdAt().matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\+00:00"));
  }

  @Test
  void baseRecordsOfDifferentRunsCannotBeCompared() {
    final RunRecord constant =
        planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}});
    final RunRecord regression =
        planRecord("regression", new double[][] {{100, 10}}, new double[][] {{50, 5}});
    final RunRecord otherSeed =
        new RunRecord(
            regression.schema(), regression.benchmark(), regression.run(), regression.approach(),
            regression.status(), regression.reason(), new RunRecord.RunSeeds(7, 2),
            regression.nEvals(), regression.timing(), regression.codeVersion(),
            regression.createdAt(), regression.instance(), regression.planning(),
            regression.objectives(), regression.front(), regression.coverage(), null);

    final IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                StudyJudging.summarise(
                    run(constant, otherSeed),
                    factors("constant", "mean", 1.0, "regression", "mean", 1.0)));
    assertEquals(
        "tiny run 0: base records with different run seeds cannot be compared",
        error.getMessage());
  }

  @Test
  void baseRecordsOfAnotherSchemaOrAnotherSourceProjectCannotBeCompared() {
    final RunRecord constant =
        planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}});
    final RunRecord regression =
        planRecord("regression", new double[][] {{100, 10}}, new double[][] {{50, 5}});
    final RunRecord oldRecord = withSchemaAndProject(regression, 1, "P");
    final RunRecord otherProject = withSchemaAndProject(regression, RunRecord.SCHEMA, "Q");
    final Map<String, Map<String, Double>> factors =
        factors("constant", "mean", 1.0, "regression", "mean", 1.0);

    final IllegalArgumentException schema =
        assertThrows(
            IllegalArgumentException.class,
            () -> StudyJudging.summarise(run(constant, oldRecord), factors));
    final IllegalArgumentException project =
        assertThrows(
            IllegalArgumentException.class,
            () -> StudyJudging.summarise(run(constant, otherProject), factors));

    assertEquals(
        "tiny run 0: base records with different schemas cannot be compared",
        schema.getMessage());
    assertEquals(
        "tiny run 0: base records with different source projects cannot be compared",
        project.getMessage());
  }

  @Test
  void aBaseThatFailedBeforeItsInstanceWasBuiltHasNoSourceProjectToCompare() {
    final RunRecord constant =
        planRecord("constant", new double[][] {{100, 10}}, new double[][] {{50, 5}});
    final RunRecord crashed =
        withSchemaAndProject(HandMadeRecords.failed("regression"), RunRecord.SCHEMA, null);

    final StudySummary summary =
        StudyJudging.summarise(
            run(constant, crashed), factors("constant", "mean", 1.0, "regression", "mean", 1.0));

    assertEquals(RunRecord.FAILED, summary.bases().get("regression").status());
  }

  private static RunRecord withSchemaAndProject(
      final RunRecord r, final int schema, final String project) {
    final RunRecord.InstanceSummary i = r.instance();
    return new RunRecord(
        schema, r.benchmark(), r.run(), r.approach(), r.status(), r.reason(), r.seeds(),
        r.nEvals(), r.timing(), r.codeVersion(), r.createdAt(),
        new RunRecord.InstanceSummary(
            i.nTasks(), i.nEmployees(), project, i.issues(), i.experience(), i.salaries()),
        r.planning(), r.objectives(), r.front(), r.coverage(), r.error());
  }

  /** A failed constant leaves every gap unknown, and unknown values are null in the JSON. */
  @Test
  void aFailedConstantGivesNullGapsInTheJson() throws Exception {
    final StudySummary summary =
        StudyJudging.summarise(
            run(
                HandMadeRecords.failed("constant"),
                planRecord("regression", new double[][] {{120, 12}}, new double[][] {{50, 5}})),
            factors("constant", "mean", 1.0, "regression", "mean", 1.0));

    final com.fasterxml.jackson.databind.JsonNode competitors =
        new com.fasterxml.jackson.databind.ObjectMapper()
            .readTree(Json.write(summary))
            .get("competitors");
    for (final String name : List.of("constant-mean", "regression-mean")) {
      for (final String field : List.of("matched_factor", "gap", "cost_gap")) {
        assertTrue(competitors.get(name).get(field).isNull(), name + " " + field);
      }
    }
    assertTrue(competitors.get("constant-mean").get("met").isNull());
    // the regression is still judged: (50, 5) meets (120, 12)
    assertEquals(1.0, competitors.get("regression-mean").get("met").asDouble());
  }
}
