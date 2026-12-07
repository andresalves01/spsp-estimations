package spsp.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * A rough timing of the hot path, printed, not asserted: one plan over 100 scenarios of a T = 30
 * reference instance, as the probabilistic approach evaluates every NSGA-II solution. See the
 * output with {@code ./gradlew test --tests spsp.evaluation.EvaluatorTimingTest -i}.
 */
class EvaluatorTimingTest {

  private static final int SCENARIOS = 100;
  private static final int WARM_UP = 3_000;
  private static final int TIMED = 200;
  private static final int BATCHES = 10;

  @Test
  void printsTheTimeOfOnePlanOverOneHundredScenariosOfAThirtyTaskInstance() throws IOException {
    for (final String name : List.of("large-inst30-15-10-7-run2", "overwork-inst30-5-10-5-run3")) {
      final JsonNode instance = EvaluatorReferenceTest.instance(name);
      final Evaluator evaluator = EvaluatorReferenceTest.evaluator(instance);
      final double[][][] plans = EvaluatorReferenceTest.plans(instance);
      final double[][] scenarios = scenarios(instance);
      double sink = 0.0;
      for (int i = 0; i < WARM_UP; i++) {
        sink += evaluator.evaluate(plans[i % plans.length], scenarios).cost()[0][0];
      }
      final StringBuilder line = new StringBuilder(name).append(':');
      for (int p = 0; p < plans.length; p++) {
        // the best of a few batches, so that other processes on the machine count less
        double micros = Double.POSITIVE_INFINITY;
        for (int batch = 0; batch < BATCHES; batch++) {
          final long start = System.nanoTime();
          for (int i = 0; i < TIMED; i++) {
            sink += evaluator.evaluate(plans[p], scenarios).duration()[0][SCENARIOS - 1];
          }
          micros = Math.min(micros, (System.nanoTime() - start) / 1e3 / TIMED);
        }
        final String plan = instance.get("plans").get(p).get("name").asText();
        line.append(String.format(" %s %.0f us", plan, micros));
      }
      System.out.println(line.append(" (sink ").append(sink > 0).append(')'));
      assertEquals(SCENARIOS, evaluator.evaluate(plans[0], scenarios).cost()[0].length);
    }
  }

  /** 100 scenarios: the reference scenarios, cycled, each effort scaled by a factor in [0.5, 2). */
  private static double[][] scenarios(JsonNode instance) {
    double[][] reference = null;
    for (final JsonNode c : instance.get("cases")) {
      if (c.get("name").asText().equals("scenarios")) {
        reference = EvaluatorReferenceTest.doubles2(c.get("efforts"));
      }
    }
    final Random rng = new Random(30);
    final double[][] scenarios = new double[SCENARIOS][];
    for (int s = 0; s < SCENARIOS; s++) {
      scenarios[s] = reference[s % reference.length].clone();
      for (int t = 0; t < scenarios[s].length; t++) {
        scenarios[s][t] *= 0.5 + 1.5 * rng.nextDouble();
      }
    }
    return scenarios;
  }
}
