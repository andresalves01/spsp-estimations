package spsp.analysis;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;

/**
 * The statistics against the scipy and numpy reference values ({@code
 * reference/statistics.json}, scipy 1.18.1, numpy 2.5.4), plus the study's rule of no test below
 * six differing pairs.
 */
class StatisticsTest {

  private static final double TOLERANCE = 1e-12;

  private static JsonNode reference(final String section) throws IOException {
    try (InputStream in = StatisticsTest.class.getResourceAsStream("/reference/statistics.json")) {
      return new ObjectMapper().readTree(in).get(section);
    }
  }

  private static double[] numbers(final JsonNode array) {
    final double[] values = new double[array.size()];
    for (int i = 0; i < values.length; i++) {
      values[i] = array.get(i).isNull() ? Double.NaN : array.get(i).asDouble();
    }
    return values;
  }

  @Test
  void theSignedRankTestGivesScipysStatisticAndPInEveryBranch() throws IOException {
    final JsonNode cases = reference("wilcoxon");
    assertEquals(17, cases.size());
    for (final JsonNode test : cases) {
      final String name = test.get("name").asText();
      final double[] x = numbers(test.get("x"));
      final double[] y = numbers(test.get("y"));
      final double[] differences = new double[x.length];
      for (int i = 0; i < x.length; i++) {
        differences[i] = x[i] - y[i];
      }
      final Statistics.SignedRank result = Statistics.wilcoxon(differences);
      assertEquals(test.get("differing").asInt(), result.differing(), name);
      assertEquals(test.get("statistic").asDouble(), result.statistic(), TOLERANCE, name);
      assertEquals(test.get("p").asDouble(), result.p(), TOLERANCE, name);
    }
  }

  @Test
  void fewerThanSixDifferingPairsGiveNoTest() throws IOException {
    for (final JsonNode test : reference("wilcoxon")) {
      final Statistics.SignedRank result =
          Statistics.signedRank(numbers(test.get("x")), numbers(test.get("y")));
      final String name = test.get("name").asText();
      assertEquals(test.get("differing").asInt(), result.differing(), name);
      if (test.get("differing").asInt() < Statistics.MIN_PAIRS) {
        assertTrue(Double.isNaN(result.p()) && Double.isNaN(result.statistic()), name);
      } else {
        assertEquals(test.get("p").asDouble(), result.p(), TOLERANCE, name);
      }
    }
  }

  @Test
  void holmKeepsNanPValuesOutOfTheCount() throws IOException {
    for (final JsonNode test : reference("holm")) {
      assertArrayEquals(
          numbers(test.get("adjusted")),
          Statistics.holm(numbers(test.get("p"))),
          TOLERANCE,
          test.get("name").asText());
    }
  }

  @Test
  void a12CountsTiesAsOneHalf() throws IOException {
    for (final JsonNode test : reference("a12")) {
      assertEquals(
          test.get("a12").asDouble(),
          Statistics.a12(
              numbers(test.get("baseline")),
              numbers(test.get("other")),
              test.get("lower_is_better").asBoolean()),
          TOLERANCE,
          test.get("name").asText());
    }
  }

  @Test
  void quantilesInterpolateLinearlyAsNumpy() throws IOException {
    for (final JsonNode test : reference("quantiles")) {
      final double[] values = numbers(test.get("values"));
      final double[] probabilities = numbers(test.get("probabilities"));
      final double[] expected = numbers(test.get("quantiles"));
      for (int i = 0; i < probabilities.length; i++) {
        assertEquals(
            expected[i],
            Statistics.quantile(values, probabilities[i]),
            TOLERANCE,
            test.get("name").asText() + " at " + probabilities[i]);
      }
    }
  }

  @Test
  void theDirectionIsTheSignedRankSumOfTheNonZeroValues() {
    // ranks of |0.1| x 7 and |-0.05| x 2: the two -0.05 share ranks 1 and 2 (1.5 each), the 0.1s
    // ranks 3..9 (6 each): 42 - 3
    final double[] gaps = {0.1, 0.1, 0.1, 0.1, 0.1, 0.1, 0.1, -0.05, -0.05, 0.0};
    assertEquals(39.0, Statistics.direction(gaps), 0.0);
    assertEquals(0.0, Statistics.direction(new double[] {0.0, 0.0}), 0.0);
  }
}
