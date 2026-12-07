package spsp.optimisation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.uma.jmetal.solution.doublesolution.DoubleSolution;
import spsp.instance.Instance;
import spsp.planning.PlanningInputs;
import spsp.study.RunRecord;

/**
 * The jMetal problem: genes in [0, 1] (gene i = employee i / T, task i % T), objectives the
 * planning inputs' promise of cost and duration, the summed violations as one constraint.
 */
class SpspProblemTest {

  /** One task, one employee at salary 100 who has its skill: duration = effort, cost = 100 x it. */
  private static final Instance ONE_TASK =
      new Instance(
          "tiny",
          new int[][] {{}},
          new boolean[][] {{true}},
          new boolean[][] {{true}},
          new double[] {100.0});

  private static DoubleSolution evaluated(final SpspProblem problem, final double... genes) {
    final DoubleSolution solution = problem.createSolution();
    for (int i = 0; i < genes.length; i++) {
      solution.variables().set(i, genes[i]);
    }
    return problem.evaluate(solution);
  }

  @Test
  void theObjectivesAreTheP90OfCostAndDurationOverTheScenarios() {
    final double[][] scenarios = new double[10][];
    for (int s = 0; s < 10; s++) {
      scenarios[s] = new double[] {10.0 - s};
    }
    final PlanningInputs planning =
        new PlanningInputs(new double[] {1.0}, scenarios, RunRecord.PROMISE_P90);

    final DoubleSolution solution = evaluated(new SpspProblem(ONE_TASK, planning), 1.0);

    // P90 of 1..10 (linear interpolation, numpy's default): 9 + 0.1 x (10 - 9) = 9.1
    assertArrayEquals(new double[] {910.0, 9.1}, solution.objectives(), 1e-9);
    assertEquals(0.0, solution.constraints()[0]);
  }

  @Test
  void aDeterministicPlanPromisesItsOwnValues() {
    final PlanningInputs planning = PlanningInputs.deterministic(new double[] {4.0});

    // dedication 0.5 rounds to level 4 (3.5 to even): 4 / 7 of a day per day
    final DoubleSolution solution = evaluated(new SpspProblem(ONE_TASK, planning), 0.5);

    final double duration = 4.0 / (4.0 / 7.0);
    assertArrayEquals(
        new double[] {100.0 * 4.0 / 7.0 * duration, duration}, solution.objectives(), 1e-9);
  }

  @Test
  void theConstraintIsMinusTheSumOfTheViolations() {
    // two tasks, each needing skill 0, which the only employee lacks
    final Instance unskilled =
        new Instance(
            "unskilled",
            new int[][] {{}, {0}},
            new boolean[][] {{true, false}, {true, false}},
            new boolean[][] {{false, true}},
            new double[] {100.0});
    final SpspProblem problem =
        new SpspProblem(unskilled, PlanningInputs.deterministic(new double[] {1.0, 1.0}));

    // task 1 unstaffed (1); skill 0 uncovered on both tasks (2)
    final DoubleSolution solution = evaluated(problem, 1.0, 0.0);

    assertEquals(-3.0, solution.constraints()[0]);
    assertEquals(1, problem.evaluations());
  }
}
