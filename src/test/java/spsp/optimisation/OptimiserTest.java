package spsp.optimisation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import spsp.data.Benchmarks;
import spsp.data.TccData;
import spsp.evaluation.Evaluation;
import spsp.evaluation.Evaluator;
import spsp.instance.Instance;
import spsp.instance.InstanceBuilder;
import spsp.planning.ApproachNames;
import spsp.planning.Approaches;
import spsp.planning.PlanningInputs;
import spsp.study.Calibration;
import spsp.study.RunRecord;
import spsp.study.Seeds;

/**
 * NSGA-II on a small instance with a small budget. NSGA-II is stochastic, so these tests check
 * what a front must hold and that a seed fixes it, not the values of the front.
 */
class OptimiserTest {

  private static final String BENCHMARK = "inst10-5-10-5";
  private static final int EVALUATIONS = 1500;

  private static TccData data;
  private static Instance instance;
  private static long seed;

  @BeforeAll
  static void build() {
    final long runSeed = Seeds.runSeed(BENCHMARK, 0);
    data = TccData.load();
    instance = InstanceBuilder.build(Benchmarks.load(BENCHMARK), runSeed, data);
    seed = Seeds.approachSeed(runSeed, ApproachNames.REGRESSION);
  }

  private static PlanningInputs onEstimates() {
    return PlanningInputs.deterministic(instance.estimates());
  }

  @Test
  void itReturnsANonEmptyFrontOfFeasibleNonDominatedPlansWithTheirPromises() {
    final FinalFront front = Optimiser.optimise(instance, onEstimates(), EVALUATIONS, seed);

    assertTrue(front.size() > 0);
    assertEquals(EVALUATIONS, front.evaluations());
    final Evaluator evaluator = new Evaluator(instance);
    final double[][] efforts = {instance.estimates()};
    for (int p = 0; p < front.size(); p++) {
      final Evaluation evaluation = evaluator.evaluate(front.dedications(p), efforts);
      assertArrayEquals(new int[] {0, 0}, evaluation.violations()[0]);
      assertArrayEquals(
          new double[] {evaluation.cost()[0][0], evaluation.duration()[0][0]},
          front.promises()[p]);
      for (int q = 0; q < front.size(); q++) {
        final double[] a = front.promises()[q];
        final double[] b = front.promises()[p];
        assertTrue(
            !(a[0] <= b[0] && a[1] <= b[1] && (a[0] < b[0] || a[1] < b[1])),
            "plan " + p + " is dominated by plan " + q);
      }
    }
  }

  @Test
  void theSameSeedGivesTheSameFront() {
    final FinalFront first = Optimiser.optimise(instance, onEstimates(), EVALUATIONS, seed);
    final FinalFront again = Optimiser.optimise(instance, onEstimates(), EVALUATIONS, seed);

    assertArrayEquals(first.planLevels(), again.planLevels());
    assertArrayEquals(first.promises(), again.promises());
  }

  @Test
  void twoOptimisationsWithTheSameSeedAmongOthersAtTheSameTimeGiveTheFrontOfOneAlone()
      throws Exception {
    final FinalFront alone = Optimiser.optimise(instance, onEstimates(), EVALUATIONS, seed);
    final PlanningInputs onAnalogies = PlanningInputs.deterministic(instance.analogies());

    final ExecutorService pool = Executors.newFixedThreadPool(6);
    final List<Future<FinalFront>> same = new ArrayList<>();
    try {
      for (int job = 0; job < 6; job++) {
        final boolean ours = job % 3 == 0;
        final long jobSeed = ours ? seed : seed + 1_000_003L * job;
        final PlanningInputs planning = ours ? onEstimates() : onAnalogies;
        final Future<FinalFront> future =
            pool.submit(() -> Optimiser.optimise(instance, planning, EVALUATIONS, jobSeed));
        if (ours) {
          same.add(future);
        }
      }
      for (final Future<FinalFront> future : same) {
        final FinalFront front = future.get();
        assertArrayEquals(alone.planLevels(), front.planLevels());
        assertArrayEquals(alone.promises(), front.promises());
      }
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void withP90PlanningInputsThePromisesAreTheLinearP90OverThe100Scenarios() {
    final long runSeed = Seeds.runSeed(BENCHMARK, 0);
    final PlanningInputs planning =
        Approaches.get(ApproachNames.PROBABILISTIC)
            .plan(
                instance,
                data.training(),
                Seeds.approachSeed(runSeed, ApproachNames.PROBABILISTIC));
    assertEquals(RunRecord.PROMISE_P90, planning.promise());
    assertEquals(100, planning.nScenarios());

    final FinalFront front = Optimiser.optimise(instance, planning, EVALUATIONS, seed);

    assertTrue(front.size() > 0);
    final Evaluator evaluator = new Evaluator(instance);
    for (int p = 0; p < front.size(); p++) {
      final Evaluation scenarios =
          evaluator.evaluate(front.dedications(p), planning.scenarioEfforts());
      assertArrayEquals(new int[] {0, 0}, scenarios.violations()[0]);
      assertArrayEquals(
          new double[] {
            Calibration.linearQuantile(scenarios.cost()[0], 0.9),
            Calibration.linearQuantile(scenarios.duration()[0], 0.9)
          },
          front.promises()[p]);
    }
  }

  @Test
  void anInstanceWithNoFeasiblePlanGivesAnEmptyFront() {
    // two tasks need skill 1, which neither employee has
    final Instance infeasible =
        new Instance(
            "infeasible-2-2",
            new int[][] {{}, {0}},
            new boolean[][] {{false, true}, {false, true}},
            new boolean[][] {{true, false}, {true, false}},
            new double[] {100.0, 200.0});

    final PlanningInputs planning = PlanningInputs.deterministic(new double[] {1.0, 1.0});

    final FinalFront front = Optimiser.optimise(infeasible, planning, 300, seed);

    assertEquals(0, front.size());
    assertEquals(300, front.evaluations());
  }
}
