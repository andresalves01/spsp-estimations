package spsp.evaluation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import spsp.instance.Instance;

/**
 * The evaluator. Expected values are worked out by hand from Chicano et al. (2011) and Minku et al.
 * (2014, Algorithm 1): tasks start when all their predecessors end; between two task
 * finishes, an employee whose dedications to the running tasks sum to more than 1 has them all
 * divided by that sum; a task progresses at the sum of its normalised dedications; cost = salary x
 * normalised dedication x time. With no overwork this is Chicano's closed form: task duration =
 * effort / sum of dedications, project duration = longest path, cost = sum of salary x dedication x
 * task duration.
 */
class EvaluatorTest {

  /**
   * The relative tolerance of the comparisons with the hand-worked values.
   */
  private static final double REL = 1e-6;

  @Test
  void aSingleTaskLastsItsEffortOverTheTeamDedicationAndCostsSalaryTimesDedicationTimesDuration() {
    final Evaluator evaluator =
        evaluator(new int[][] {{}}, new boolean[][] {{true}}, new boolean[][] {{true}, {true}},
            new double[] {100.0, 200.0});
    // employee 0 full time, employee 1 at 3/7: team = 10/7, duration = 10 / (10/7) = 7
    final double[][][] plans = {{{1.0}, {3 / 7.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{10.0}});

    assertClose(new double[][] {{7.0}}, result.duration());
    // cost = (100 * 1 + 200 * 3/7) * 7 = 700 + 600
    assertClose(new double[][] {{1300.0}}, result.cost());
    assertArrayEquals(new int[][] {{0, 0}}, result.violations());
  }

  @Test
  void twoTasksInSeriesEndToEndAndCostAddsOverTasks() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {0}});
    // employee 0 full time on both tasks (one after the other), employee 1 full time on task 1
    final double[][][] plans = {{{1.0, 1.0}, {0.0, 1.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{4.0, 6.0}});

    // task 0: 4 / 1 = 4 days; task 1: 6 / 2 = 3 days, starting at 4
    assertClose(new double[][] {{7.0}}, result.duration());
    // task 0: 10 * 1 * 4 = 40; task 1: (10 + 20) * 3 = 90
    assertClose(new double[][] {{130.0}}, result.cost());
    assertArrayEquals(new int[][] {{0, 0}}, result.violations());
  }

  @Test
  void twoTasksInParallelLastAsLongAsTheLongerOne() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {}});
    final double[][][] plans = {{{1.0, 0.0}, {0.0, 1.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{4.0, 6.0}});

    assertClose(new double[][] {{6.0}}, result.duration());
    // 10 * 1 * 4 + 20 * 1 * 6
    assertClose(new double[][] {{160.0}}, result.cost());
    assertArrayEquals(new int[][] {{0, 0}}, result.violations());
  }

  @Test
  void tasksFinishingAtTheSameInstantStartTheirSuccessorAtThatInstant() {
    final Evaluator evaluator =
        evaluator(
            new int[][] {{}, {}, {0, 1}},
            new boolean[][] {{true}, {true}, {true}},
            new boolean[][] {{true}, {true}},
            new double[] {10.0, 20.0});
    // task 0: employee 0 at 1/7 on effort 0.3/7 (0.3 days); task 1: employee 1 at 3/7 on effort
    // 0.9/7 (0.3 days); then both full time on task 2 (effort 1.2): 0.6 days
    final double[][][] plans = {{{1 / 7.0, 0.0, 1.0}, {0.0, 3 / 7.0, 1.0}}};

    final Evaluation result =
        evaluator.evaluate(plans, new double[][] {{0.3 / 7, 0.9 / 7, 1.2}});

    assertClose(new double[][] {{0.9}}, result.duration(), 1e-12);
    // (10 * 1/7 + 20 * 3/7) * 0.3 + 30 * 0.6
    assertClose(new double[][] {{3.0 + 18.0}}, result.cost(), 1e-12);
  }

  @Test
  void manyPlansAreScoredAgainstManyEffortScenariosInOneCall() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {0}});
    final double[][][] plans = {
      {{1.0, 1.0}, {0.0, 1.0}}, // plan A: as in the series test
      {{1.0, 0.0}, {0.0, 1.0}}, // plan B: one employee per task
    };
    final double[][] scenarios = {{4.0, 6.0}, {2.0, 12.0}, {8.0, 0.0}};

    final Evaluation result = evaluator.evaluate(plans, scenarios);

    // plan A: task 0 = e0 days at cost 10 / day, task 1 = e1 / 2 days at cost 30 / day
    // plan B: task 0 = e0 days at cost 10 / day, task 1 = e1 days at cost 20 / day
    assertClose(new double[][] {{7.0, 8.0, 8.0}, {10.0, 14.0, 8.0}}, result.duration());
    assertClose(new double[][] {{130.0, 200.0, 80.0}, {160.0, 260.0, 80.0}}, result.cost());
    assertEquals(2, result.violations().length);
  }

  @Test
  void oneEmployeeFullTimeOnTwoParallelTasksWorksHalfSpeedOnEachThenFullSpeedOnTheRest() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {}});
    // employee 0 alone, at 1 on both tasks: load 2, so 1/2 on each while both run
    final double[][][] plans = {{{1.0, 1.0}, {0.0, 0.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{2.0, 4.0}});

    // [0, 4): both at 1/2, task 0 (effort 2) ends at 4, task 1 has 4 - 2 = 2 left; [4, 6): task 1
    // at 1
    assertClose(new double[][] {{6.0}}, result.duration());
    // employee 0 is paid full time for 6 days: 10 * 6
    assertClose(new double[][] {{60.0}}, result.cost());
    assertArrayEquals(new int[][] {{0, 0}}, result.violations());
  }

  @Test
  void anOverloadedEmployeeKeepsTheRatioBetweenItsDedications() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {}});
    // employee 0 at 1 on task 0 and 4/7 on task 1, employee 1 at 3/7 on task 1
    final double[][][] plans = {{{1.0, 4 / 7.0}, {0.0, 3 / 7.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{4.0, 6.0}});

    // employee 0's load is 11/7, so it works 7/11 on task 0 and 4/11 on task 1 (ratio 7 : 4
    // kept); task 1 runs at 4/11 + 3/7 = 61/77.
    // [0, 44/7): task 0 ends at 4 / (7/11) = 44/7; task 1 has 6 - 44/7 * 61/77 = 50/49 left
    // [44/7, 44/7 + 50/49): task 1 at 4/7 + 3/7 = 1
    assertClose(new double[][] {{44 / 7.0 + 50 / 49.0}}, result.duration());
    // first interval: (10 * 1 + 20 * 3/7) * 44/7; second: (10 * 4/7 + 20 * 3/7) * 50/49
    assertClose(
        new double[][] {{130 / 7.0 * 44 / 7.0 + 100 / 7.0 * 50 / 49.0}}, result.cost());
  }

  @Test
  void anOverloadedEmployeeFinishesTogetherTwoTasksWhoseEffortsAreInItsDedicationRatio() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {}});
    // employee 0 alone: 1 on task 0 (effort 2) and 4/7 on task 1 (effort 8/7), the ratio 7 : 4 of
    // the efforts
    final double[][][] plans = {{{1.0, 4 / 7.0}, {0.0, 0.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{2.0, 8 / 7.0}});

    // load 11/7: 7/11 on task 0 and 4/11 on task 1, both end at 22/7 (= 2 / (7/11) = (8/7) /
    // (4/11))
    assertClose(new double[][] {{22 / 7.0}}, result.duration());
    assertClose(new double[][] {{10 * 22 / 7.0}}, result.cost());
  }

  @Test
  void anUnderloadedEmployeeIsNeverScaledUp() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {}});
    // employee 0 at 2/7 on task 0 and 3/7 on task 1: load 5/7 < 1, so both keep their dedication
    final double[][][] plans = {{{2 / 7.0, 3 / 7.0}, {0.0, 0.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{2.0, 3.0}});

    // both tasks last 7 days; employee 0 is paid 5/7 of full time for 7 days
    assertClose(new double[][] {{7.0}}, result.duration());
    assertClose(new double[][] {{50.0}}, result.cost());
  }

  @Test
  void costPaysAnOverloadedEmployeeForItsNormalisedDedicationOnly() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {}});
    // employee 0 at 1 on two parallel tasks of effort 2: half speed on each, both end at 4
    final double[][][] plans = {{{1.0, 1.0}, {0.0, 0.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{2.0, 2.0}});

    assertClose(new double[][] {{4.0}}, result.duration());
    // paid full time for 4 days (10 * 4), not its genes 1 + 1 for 4 days (10 * 2 * 4 = 80)
    assertClose(new double[][] {{40.0}}, result.cost());
  }

  @Test
  void costOfOverloadWithUnequalSalariesUsesTheNormalisedDedications() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {}});
    // employee 0 (salary 10) at 1 on both tasks, employee 1 (salary 20) at 1 on task 1; efforts 3
    // and 6
    final double[][][] plans = {{{1.0, 1.0}, {0.0, 1.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{3.0, 6.0}});

    // employee 0 works 1/2 on each task: task 0 runs at 1/2 (would end at 6), task 1 at 1/2 + 1 =
    // 3/2; [0, 4): task 1 ends at 6 / (3/2) = 4, task 0 has 3 - 4 * 1/2 = 1 left; [4, 5): task 0
    // at 1
    assertClose(new double[][] {{5.0}}, result.duration());
    // [0, 4): employee 0 paid 10 * 1, employee 1 paid 20 * 1 -> 30 * 4; [4, 5): 10 * 1
    assertClose(new double[][] {{130.0}}, result.cost());
  }

  @Test
  void normalisationAppliesInEveryScenarioOfOneCall() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {}});
    final double[][][] plans = {
      {{1.0, 1.0}, {0.0, 0.0}}, // plan A: employee 0 alone on both parallel tasks
      {{1.0, 0.0}, {0.0, 1.0}}, // plan B: one employee per task
    };
    final double[][] scenarios = {{2.0, 4.0}, {4.0, 4.0}};

    final Evaluation result = evaluator.evaluate(plans, scenarios);

    // plan A, scenario 0: as in the half-speed test, 6 days, cost 60;
    // plan A, scenario 1: both at 1/2 for 8 days, cost 80 (task 0 running longer overloads
    // employee 0 longer)
    // plan B: max(e0, e1) days, cost 10 e0 + 20 e1
    assertClose(new double[][] {{6.0, 8.0}, {4.0, 4.0}}, result.duration());
    assertClose(new double[][] {{60.0, 80.0}, {100.0, 120.0}}, result.cost());
    assertEquals(2, result.violations().length);
  }

  @Test
  void aMissingSkillAndAnUnstaffedTaskAreCountedAsViolations() {
    // task 0 needs skills 0 and 1, task 1 needs skill 1; employee 0 has skill 0, employee 1 has
    // skill 1
    final Evaluator evaluator =
        twoTasks(
            new int[][] {{}, {}},
            new boolean[][] {{true, true}, {false, true}},
            new boolean[][] {{true, false}, {false, true}});
    // only employee 0 on task 0, nobody on task 1
    final double[][][] plans = {{{1.0, 0.0}, {0.0, 0.0}}};

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{4.0, 6.0}});

    // one unstaffed task; uncovered: skill 1 of task 0 and skill 1 of task 1
    assertArrayEquals(new int[][] {{1, 2}}, result.violations());
  }

  @Test
  void theSameStaffingCoversTheSkillsOnceTheOtherEmployeeJoins() {
    final Evaluator evaluator =
        twoTasks(
            new int[][] {{}, {}},
            new boolean[][] {{true, true}, {false, true}},
            new boolean[][] {{true, false}, {false, true}});
    final double[][][] plans = {{{1.0, 0.0}, {1 / 7.0, 6 / 7.0}}}; // employee 1: 1/7 + 6/7 = 1

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{4.0, 6.0}});

    assertArrayEquals(new int[][] {{0, 0}}, result.violations());
  }

  @Test
  void overworkIsNoLongerAViolation() {
    final Evaluator evaluator = twoTasks(new int[][] {{}, {}});
    // employee 0 at 1 on two parallel tasks: load 2
    final Evaluation result =
        evaluator.evaluate(new double[][][] {{{1.0, 1.0}, {0.0, 0.0}}}, new double[][] {{2, 4}});

    assertEquals(0, Evaluator.UNSTAFFED_TASKS);
    assertEquals(1, Evaluator.MISSING_SKILLS);
    assertArrayEquals(new int[][] {{0, 0}}, result.violations());
  }

  @Test
  void dedicationsAreRoundedToTheEightLevelsBeforeScoring() {
    final Evaluator evaluator =
        evaluator(new int[][] {{}}, new boolean[][] {{true}}, new boolean[][] {{true}, {true}},
            new double[] {100.0, 200.0});
    final double[][][] plans = {
      {{0.95}, {0.3}}, // 0.95 * 7 = 6.65 -> 1; 0.3 * 7 = 2.1 -> 2/7: team 9/7
      {{0.95}, {0.07}}, // 0.07 * 7 = 0.49 -> 0: employee 1 is not assigned at all
    };

    final Evaluation result = evaluator.evaluate(plans, new double[][] {{9.0}});

    // plan 1: 9 / (9/7) = 7 days, cost (100 + 200 * 2/7) * 7 = 1100; plan 2: 9 days, cost 900
    assertClose(new double[][] {{7.0}, {9.0}}, result.duration());
    assertClose(new double[][] {{1100.0}, {900.0}}, result.cost());
  }

  @Test
  void aDedicationThatRoundsToZeroDoesNotCoverASkill() {
    // only employee 1 has the required skill, and its 0.07 rounds to level 0
    final Evaluator evaluator =
        evaluator(new int[][] {{}}, new boolean[][] {{true}}, new boolean[][] {{false}, {true}},
            new double[] {100.0, 200.0});

    final Evaluation result =
        evaluator.evaluate(new double[][][] {{{1.0}, {0.07}}}, new double[][] {{9.0}});

    assertArrayEquals(new int[][] {{0, 1}}, result.violations());
  }

  @Test
  void aDedicationIsRoundedToTheNearestLevelAfterClippingToTheUnitInterval() {
    assertEquals(0, Evaluator.level(-0.3));
    assertEquals(0, Evaluator.level(0.07)); // 0.49
    assertEquals(1, Evaluator.level(0.08)); // 0.56
    assertEquals(2, Evaluator.level(0.3)); // 2.1
    assertEquals(7, Evaluator.level(0.95)); // 6.65
    assertEquals(7, Evaluator.level(1.4));
    // halves go to the even level
    assertEquals(2, Evaluator.level(2.5 / 7));
    assertEquals(4, Evaluator.level(3.5 / 7));
  }

  /** The factor ladder relies on it. */
  @Test
  void effortsTimesKGivePlanValuesTimesKAlsoWithOverwork() {
    final Evaluator evaluator =
        evaluator(
            new int[][] {{}, {}, {0, 1}},
            new boolean[][] {{true}, {true}, {true}},
            new boolean[][] {{true}, {true}},
            new double[] {100.0, 200.0});
    // employee 0 works full time on the two parallel tasks at once (overwork, normalised by its
    // sum of 2)
    final double[][][] plans = {
      {{1.0, 1.0, 1.0}, {0.0, 3 / 7.0, 1.0}}, {{1.0, 0.0, 0.5}, {0.0, 1.0, 0.5}}
    };
    final double[] efforts = {4.0, 6.0, 3.0};
    final double[] scaledEfforts = {4.0 * 2.6, 6.0 * 2.6, 3.0 * 2.6};

    final Evaluation once = evaluator.evaluate(plans, new double[][] {efforts});
    final Evaluation scaled = evaluator.evaluate(plans, new double[][] {scaledEfforts});

    assertClose(times(once.duration(), 2.6), scaled.duration());
    assertClose(times(once.cost(), 2.6), scaled.cost());
  }

  private static double[][] times(double[][] values, double k) {
    final double[][] scaled = new double[values.length][];
    for (int i = 0; i < values.length; i++) {
      scaled[i] = new double[values[i].length];
      for (int j = 0; j < values[i].length; j++) {
        scaled[i][j] = values[i][j] * k;
      }
    }
    return scaled;
  }

  private static Evaluator twoTasks(int[][] predecessors) {
    return twoTasks(
        predecessors, new boolean[][] {{true}, {true}}, new boolean[][] {{true}, {true}});
  }

  private static Evaluator twoTasks(
      int[][] predecessors, boolean[][] requiredSkills, boolean[][] employeeSkills) {
    return evaluator(predecessors, requiredSkills, employeeSkills, new double[] {10.0, 20.0});
  }

  private static Evaluator evaluator(
      int[][] predecessors,
      boolean[][] requiredSkills,
      boolean[][] employeeSkills,
      double[] salaries) {
    return new Evaluator(
        new Instance("tiny", predecessors, requiredSkills, employeeSkills, salaries));
  }

  static void assertClose(double[][] expected, double[][] actual) {
    assertClose(expected, actual, REL);
  }

  static void assertClose(double[][] expected, double[][] actual, double rel) {
    if (expected.length != actual.length) {
      throw new AssertionError("expected " + expected.length + " rows, got " + actual.length);
    }
    for (int p = 0; p < expected.length; p++) {
      if (expected[p].length != actual[p].length) {
        throw new AssertionError("row " + p + ": expected " + expected[p].length + " columns");
      }
      for (int s = 0; s < expected[p].length; s++) {
        final double e = expected[p][s];
        final double a = actual[p][s];
        if (Math.abs(a - e) > rel * Math.abs(e) + 1e-12) {
          throw new AssertionError("[" + p + "][" + s + "]: expected " + e + ", got " + a);
        }
      }
    }
  }
}
