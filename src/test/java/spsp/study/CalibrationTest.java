package spsp.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import spsp.data.Issue;
import spsp.data.TccData;

/** The calibration factors, from the training error factors. */
class CalibrationTest {

  private static final double TOLERANCE = 1e-12;

  private static Issue issue(final double observed, final double estimate, final double analogy) {
    return new Issue("id", "KEY-1", "p", "Bug", estimate, analogy, observed);
  }

  private static void assertRungs(
      final Map<String, Double> expected, final Map<String, Double> actual) {
    assertRungs(expected, actual, TOLERANCE);
  }

  private static void assertRungs(
      final Map<String, Double> expected, final Map<String, Double> actual, final double within) {
    assertEquals(expected.keySet(), actual.keySet());
    expected.forEach((rung, value) -> assertEquals(value, actual.get(rung), within, rung));
  }

  @Test
  void eachBaseGetsTheRatioOfSumsAndLinearQuantilesOfItsTrainingErrorFactors() {
    final List<Issue> training =
        List.of(
            issue(2.0, 1.0, 4.0),
            issue(4.0, 4.0, 4.0),
            issue(6.0, 3.0, 4.0),
            issue(8.0, 2.0, 4.0),
            issue(10.0, 10.0, 4.0));

    final Map<String, Map<String, Double>> factors = Calibration.factors(training);

    assertEquals(List.of("constant", "analogy", "regression"), List.copyOf(factors.keySet()));
    // the mean rung is sum observed / sum base: 30 / 30 for the constant (6 each), 30 / 20 for
    // the analogy and the regression.
    // constant: the training median (6) for every issue, r = 1/3, 2/3, 1, 4/3, 5/3, sorted
    // already; linear quantile at position q x 4: P75 -> 3, P80 -> 3.2, P90 -> 3.6
    assertRungs(
        Map.of("mean", 1.0, "p75", 4 / 3.0, "p80", 4 / 3.0 + 0.2 / 3, "p90", 4 / 3.0 + 0.6 / 3),
        factors.get("constant"));
    // analogy: 4 for every issue, r = 0.5, 1, 1.5, 2, 2.5
    assertRungs(
        Map.of("mean", 1.5, "p75", 2.0, "p80", 2.1, "p90", 2.3), factors.get("analogy"));
    // regression: r = 2, 1, 2, 4, 1 -> sorted 1, 1, 2, 2, 4; the mean of these ratios would be 2,
    // the ratio of sums is 1.5
    assertRungs(
        Map.of("mean", 1.5, "p75", 2.0, "p80", 2.4, "p90", 3.2), factors.get("regression"));
    assertEquals(
        List.of("mean", "p75", "p80", "p90"), List.copyOf(factors.get("analogy").keySet()));
  }

  @Test
  void theRealFactorsArePinned() {
    final Map<String, Map<String, Double>> factors =
        Calibration.factors(TccData.load().training());

    // the constant's factors, to three decimals
    assertRungs(
        Map.of("mean", 1.252, "p75", 1.600, "p80", 2.000, "p90", 2.600),
        factors.get("constant"),
        5e-4);
    assertRungs(
        Map.of("mean", 1.313, "p75", 1.660, "p80", 1.901, "p90", 2.744),
        factors.get("regression"),
        5e-4);
    assertEquals(2.7435, factors.get("regression").get("p90"), 5e-5);
    // 41 training issues took exactly twice their analogy, so P75 and P80 fall on the same value
    assertRungs(
        Map.of("mean", 1.154, "p75", 2.000, "p80", 2.000, "p90", 3.220),
        factors.get("analogy"),
        5e-4);
    assertEquals(factors.get("analogy").get("p75"), factors.get("analogy").get("p80"));
  }

  /** Every quantile case of the reference export, computed by numpy's np.quantile. */
  @Test
  void linearQuantilesMatchNumpyOnEveryReferenceCase() throws IOException {
    final JsonNode cases;
    try (InputStream in = getClass().getResourceAsStream("/reference/statistics.json")) {
      cases = new ObjectMapper().readTree(in).get("quantiles");
    }
    assertTrue(cases.size() > 0);
    for (final JsonNode quantile : cases) {
      final double[] values = doubles(quantile.get("values"));
      final double[] levels = doubles(quantile.get("probabilities"));
      final double[] expected = doubles(quantile.get("quantiles"));
      for (int i = 0; i < levels.length; i++) {
        assertEquals(
            expected[i],
            Calibration.linearQuantile(values, levels[i]),
            1e-12 * Math.abs(expected[i]),
            quantile.get("name").asText() + " at " + levels[i]);
      }
    }
  }

  private static double[] doubles(final JsonNode array) {
    final double[] values = new double[array.size()];
    for (int i = 0; i < values.length; i++) {
      values[i] = array.get(i).asDouble();
    }
    return values;
  }
}
