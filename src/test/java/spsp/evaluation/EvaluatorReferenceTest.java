package spsp.evaluation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import spsp.instance.Instance;

/**
 * Every instance and plan of the reference export ({@code src/test/resources/reference/},
 * written by the Python evaluator) gives the exported cost, duration and violations within 1e-7
 * relative tolerance, under the estimates, the observed durations and the scenarios. The instances
 * are read as inputs, not rebuilt.
 */
class EvaluatorReferenceTest {

  // 1e-7: the Python evaluator computed Minku's factor in float32 (half an ulp is 6e-8 relative),
  // so its exported values differ from the exact factor by up to about 2e-8 relative on
  // overloaded plans
  private static final double REL = 1e-7;

  private static final List<String> CASES = List.of("estimates", "observed", "scenarios");

  @ParameterizedTest
  @ValueSource(
      strings = {
        "small-inst10-5-10-5-run0",
        "medium-inst20-10-10-5-run1",
        "large-inst30-15-10-7-run2",
        "overwork-inst30-5-10-5-run3"
      })
  void everyPlanGivesThePythonCostDurationAndViolations(String name) throws IOException {
    final JsonNode instance = instance(name);
    final Evaluator evaluator = evaluator(instance);
    final double[][][] dedications = plans(instance);
    final JsonNode cases = instance.get("cases");
    assertEquals(CASES.size(), cases.size());

    for (int i = 0; i < cases.size(); i++) {
      final JsonNode c = cases.get(i);
      assertEquals(CASES.get(i), c.get("name").asText());
      final Evaluation result = evaluator.evaluate(dedications, doubles2(c.get("efforts")));

      EvaluatorTest.assertClose(doubles2(c.get("cost")), result.cost(), REL);
      EvaluatorTest.assertClose(doubles2(c.get("duration")), result.duration(), REL);
      assertArrayEquals(ints(c.get("violations")), result.violations(), c.get("name").asText());
    }
  }

  /** A reference instance by its file name without {@code .json}. */
  static JsonNode instance(String name) throws IOException {
    return read("/reference/instances/" + name + ".json");
  }

  /**
   * The evaluator of a reference instance's structure and salaries (its bound issues play no part:
   * each case gives its efforts).
   */
  static Evaluator evaluator(JsonNode instance) {
    return new Evaluator(
        new Instance(
            instance.get("benchmark").asText(),
            ints(instance.get("predecessors")),
            booleans(instance.get("required_skills")),
            booleans(instance.get("employee_skills")),
            doubles(instance.get("salaries"))));
  }

  /** A reference instance's plans as P x E x T dedications, level / 7. */
  static double[][][] plans(JsonNode instance) {
    final JsonNode plans = instance.get("plans");
    final double[][][] dedications = new double[plans.size()][][];
    for (int p = 0; p < plans.size(); p++) {
      final int[][] levels = ints(plans.get(p).get("levels"));
      dedications[p] = new double[levels.length][];
      for (int e = 0; e < levels.length; e++) {
        dedications[p][e] = new double[levels[e].length];
        for (int t = 0; t < levels[e].length; t++) {
          dedications[p][e][t] = levels[e][t] / (double) Evaluator.LEVELS;
        }
      }
    }
    return dedications;
  }

  private static JsonNode read(String resource) throws IOException {
    try (InputStream in = EvaluatorReferenceTest.class.getResourceAsStream(resource)) {
      return new ObjectMapper().readTree(in);
    }
  }

  /** A JSON number, or NaN for null (the export writes NaN and infinity as null). */
  private static double number(JsonNode node) {
    return node.isNull() ? Double.NaN : node.asDouble();
  }

  private static double[] doubles(JsonNode array) {
    final double[] values = new double[array.size()];
    for (int i = 0; i < values.length; i++) {
      values[i] = number(array.get(i));
    }
    return values;
  }

  static double[][] doubles2(JsonNode array) {
    final double[][] values = new double[array.size()][];
    for (int i = 0; i < values.length; i++) {
      values[i] = doubles(array.get(i));
    }
    return values;
  }

  private static int[][] ints(JsonNode array) {
    final int[][] values = new int[array.size()][];
    for (int i = 0; i < values.length; i++) {
      final JsonNode row = array.get(i);
      values[i] = new int[row.size()];
      for (int j = 0; j < row.size(); j++) {
        values[i][j] = row.get(j).asInt();
      }
    }
    return values;
  }

  private static boolean[][] booleans(JsonNode array) {
    final boolean[][] values = new boolean[array.size()][];
    for (int i = 0; i < values.length; i++) {
      final JsonNode row = array.get(i);
      values[i] = new boolean[row.size()];
      for (int j = 0; j < row.size(); j++) {
        values[i][j] = row.get(j).asBoolean();
      }
    }
    return values;
  }
}
