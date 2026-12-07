package spsp.optimisation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import spsp.data.Benchmarks;
import spsp.data.TccData;
import spsp.instance.Instance;
import spsp.instance.InstanceBuilder;
import spsp.planning.ApproachNames;
import spsp.planning.Approaches;
import spsp.planning.PlanningInputs;
import spsp.study.Seeds;

/**
 * A timing of whole optimisations, printed, not asserted, and run only when asked for, since it
 * takes about a minute: {@code SPSP_TIMING=1 ./gradlew test --tests
 * spsp.optimisation.OptimiserTimingTest -i}.
 */
@EnabledIfEnvironmentVariable(named = "SPSP_TIMING", matches = "1")
class OptimiserTimingTest {

  @Test
  void printsTheTimeOfOneHundredThousandEvaluationsOnTwentyTaskInstances() {
    final TccData data = TccData.load();
    for (final String benchmark : List.of("inst20-5-10-5", "inst20-10-10-5", "inst20-15-10-7")) {
      final long runSeed = Seeds.runSeed(benchmark, 0);
      final Instance instance = InstanceBuilder.build(Benchmarks.load(benchmark), runSeed, data);
      for (final String approach : List.of(ApproachNames.REGRESSION, ApproachNames.PROBABILISTIC)) {
        final long seed = Seeds.approachSeed(runSeed, approach);
        final PlanningInputs planning =
            Approaches.get(approach).plan(instance, data.training(), seed);
        // the probabilistic approach is about 100 times slower per evaluation: time a tenth
        final int evaluations = approach.equals(ApproachNames.PROBABILISTIC) ? 10_000 : 100_000;
        final long start = System.nanoTime();
        final FinalFront front = Optimiser.optimise(instance, planning, evaluations, seed);
        final double seconds = (System.nanoTime() - start) / 1e9;
        System.out.printf(
            "%s %s: %d evaluations in %.1f s, %d plans%n",
            benchmark, approach, front.evaluations(), seconds, front.size());
        assertEquals(evaluations, front.evaluations());
      }
    }
  }
}
