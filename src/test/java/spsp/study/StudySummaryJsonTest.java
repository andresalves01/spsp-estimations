package spsp.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import spsp.study.StudySummary.BaseStatus;
import spsp.study.StudySummary.Competitor;
import spsp.study.StudySummary.Oracle;
import spsp.study.StudySummary.Pair;
import spsp.study.StudySummary.Regret;

class StudySummaryJsonTest {

  private static String resource(final String name) throws IOException {
    try (InputStream in =
        StudySummaryJsonTest.class.getResourceAsStream("/python-records/" + name)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  void theStudysNamesAreTheArticles() {
    assertEquals(
        Map.of("constant", "constant", "analogy", "analogy", "regression", "regression"),
        StudySummary.BASES);
    assertEquals(
        List.of("constant", "analogy", "regression"), List.copyOf(StudySummary.BASES.keySet()));
    assertEquals(List.of("mean", "p75", "p80", "p90"), StudySummary.RUNGS);
    assertEquals("regression-p80", StudySummary.competitorName("regression", "p80"));
    assertEquals(
        List.of(
            "constant-mean", "constant-p75", "constant-p80", "constant-p90",
            "analogy-mean", "analogy-p75", "analogy-p80", "analogy-p90",
            "regression-mean", "regression-p75", "regression-p80", "regression-p90"),
        StudySummary.COMPETITORS);
    assertEquals(List.of("regression-uncalibrated", "probabilistic"), StudySummary.EXTRAS);
  }

  /** A study summary written by the Python study (schema 5, the old base names). */
  @Test
  void readsAPythonStudySummaryAndWritesTheSameJson() throws IOException {
    final String python = resource("study-summary.json");
    final StudySummary summary = Json.readStudySummary(python);
    assertEquals(5, summary.schema());
    assertEquals(3451572994L, summary.seedRun());
    assertEquals(2.7435095157112825, summary.factors().get("tcc").get("p90"));
    assertEquals(96, summary.bases().get("constant").frontSize());
    assertEquals(0.0, summary.competitors().get("tcc-mean").gap());
    assertTrue(summary.competitors().get("analogy-mean").onFront());
    assertEquals(List.of("analogy-mean", "tcc-mean"), summary.front());
    assertEquals(5.7081636014350305, summary.oracle().shortestRealised().duration());
    assertEquals(0.030514365047585867, summary.oracle().regret().get("constant").hypervolume());
    assertNull(summary.oracle().skipped());

    final ObjectMapper plain = new ObjectMapper();
    assertEquals(plain.readTree(python), plain.readTree(Json.write(summary)));
  }

  private static Competitor competitor(final String base, final double met) {
    return new Competitor(
        base, "p80", 2.0, "ok", null, met, 3.5, 6.0, 0.3, 1.9, Double.NaN, 0.33, false);
  }

  private static StudySummary handMade() {
    final Map<String, Map<String, Double>> factors = new LinkedHashMap<>();
    factors.put("constant", Map.of("p80", 2.0));
    factors.put("regression", Map.of("p80", 1.9));
    final Map<String, Competitor> competitors = new LinkedHashMap<>();
    competitors.put("constant-p80", competitor("constant", 1.0));
    competitors.put("regression-p80", competitor("regression", Double.POSITIVE_INFINITY));
    return new StudySummary(
        StudySummary.SCHEMA,
        "inst10-5-10-5",
        0,
        2743742835L,
        2000,
        RunRecord.OBJECTIVES,
        StudySummary.QUANTILE_METHOD,
        factors,
        Map.of("constant", new BaseStatus("constant", "ok", null, 3)),
        Map.of("analogy", "no analogy record in this run"),
        new Pair(Double.NaN, 6.0),
        competitors,
        List.of("constant-p80"),
        Oracle.skipped("no oracle record in this run"),
        "2026-11-28T12:00:00+00:00");
  }

  @Test
  void writeThenReadGivesTheSameValues() {
    final StudySummary read = Json.readStudySummary(Json.write(handMade()));
    assertEquals(StudySummary.SCHEMA, read.schema());
    assertEquals(handMade().factors(), read.factors());
    assertEquals(handMade().bases(), read.bases());
    assertEquals(handMade().skipped(), read.skipped());
    assertEquals(
        handMade().competitors().get("constant-p80"), read.competitors().get("constant-p80"));
    assertEquals(
        List.copyOf(handMade().competitors().keySet()),
        List.copyOf(read.competitors().keySet()));
    assertEquals(handMade().front(), read.front());
    assertEquals(handMade().oracle(), read.oracle());
    assertEquals("2026-11-28T12:00:00+00:00", read.createdAt());
  }

  @Test
  void nanAndInfinityAreWrittenAsNullAndReadAsNan() throws IOException {
    final JsonNode tree = new ObjectMapper().readTree(Json.write(handMade()));
    assertTrue(tree.at("/shortest_realised/cost").isNull());
    assertTrue(tree.at("/competitors/constant-p80/gap").isNull());
    assertTrue(tree.at("/competitors/regression-p80/met").isNull());
    assertTrue(tree.at("/oracle/shortest_realised").isNull());
    assertTrue(tree.at("/oracle/status").isNull());
    final StudySummary read = Json.readStudySummary(Json.write(handMade()));
    assertTrue(Double.isNaN(read.shortestRealised().cost()));
    assertTrue(Double.isNaN(read.competitors().get("regression-p80").met()));
    assertNull(read.oracle().shortestRealised());
    assertEquals("no oracle record in this run", read.oracle().skipped());
    assertFalse(read.competitors().get("regression-p80").isJudged());
  }

  @Test
  void anOkOracleKeepsItsRegretAndPromisesAgainstTheCeiling() {
    final Oracle oracle =
        new Oracle(
            "oracle",
            "ok",
            null,
            null,
            new Pair(100.0, 5.0),
            Map.of("constant", new Regret(1.01, 0.98, -0.2)),
            Map.of("constant-p80", 1.4));
    final StudySummary summary = handMade();
    final StudySummary withOracle =
        new StudySummary(
            summary.schema(), summary.benchmark(), summary.run(), summary.seedRun(),
            summary.nEvals(), summary.objectives(), summary.quantileMethod(), summary.factors(),
            summary.bases(), summary.skipped(), summary.shortestRealised(), summary.competitors(),
            summary.front(), oracle, summary.createdAt());
    assertEquals(oracle, Json.readStudySummary(Json.write(withOracle)).oracle());
  }
}
