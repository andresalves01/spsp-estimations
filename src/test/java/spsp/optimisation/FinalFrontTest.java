package spsp.optimisation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The final front of a last population: feasible, non-dominated, distinct after rounding
 * to the eight levels, sorted by cost then duration.
 *
 * <p>Populations of one employee and two tasks: genes {g0, g1} are the plan's two dedications.
 */
class FinalFrontTest {

  private static FinalFront front(
      final double[][] genes, final double[][] objectives, final int[] violations) {
    return FinalFront.of(1, 2, genes, objectives, violations, 300);
  }

  @Test
  void itDropsInfeasibleAndDominatedPlansAndSortsByCostThenDuration() {
    final double[][] genes = {
      {1.0, 1.0}, // dominated by the next plan
      {6 / 7.0, 5 / 7.0},
      {0.0, 0.0}, // infeasible, and better than every other on both objectives
      {2 / 7.0, 1 / 7.0},
    };
    final double[][] objectives = {{5.0, 5.0}, {3.0, 2.0}, {0.0, 0.0}, {1.0, 4.0}};

    final FinalFront front = front(genes, objectives, new int[] {0, 0, 2, 0});

    assertEquals(2, front.size());
    assertArrayEquals(new int[][] {{2, 1}}, front.planLevels()[0]);
    assertArrayEquals(new int[][] {{6, 5}}, front.planLevels()[1]);
    assertArrayEquals(new double[][] {{1.0, 4.0}, {3.0, 2.0}}, front.promises());
    assertEquals(300, front.evaluations());
  }

  @Test
  void plansThatRoundToTheSameLevelsCountOnce() {
    // 0.5 x 7 = 3.5 and 0.52 x 7 = 3.64 both round to level 4
    final double[][] genes = {{0.5, 1.0}, {0.52, 1.0}, {0.3, 0.2}};
    final double[][] objectives = {{2.0, 3.0}, {2.0, 3.0}, {1.0, 6.0}};

    final FinalFront front = front(genes, objectives, new int[] {0, 0, 0});

    assertEquals(2, front.size());
    assertArrayEquals(new int[][] {{2, 1}}, front.planLevels()[0]);
    assertArrayEquals(new int[][] {{4, 7}}, front.planLevels()[1]);
    assertArrayEquals(new double[][] {{4 / 7.0, 1.0}}, front.dedications(1));
  }

  @Test
  void distinctPlansWithEqualPromisesAreBothKeptInTheOrderOfTheirLevels() {
    final double[][] genes = {{1.0, 0.0}, {0.0, 1.0}};
    final double[][] objectives = {{2.0, 3.0}, {2.0, 3.0}};

    final FinalFront front = front(genes, objectives, new int[] {0, 0});

    assertEquals(2, front.size());
    assertArrayEquals(new int[][] {{0, 7}}, front.planLevels()[0]);
    assertArrayEquals(new int[][] {{7, 0}}, front.planLevels()[1]);
  }

  @Test
  void aPopulationWithNoFeasiblePlanGivesAnEmptyFront() {
    final double[][] genes = {{0.0, 0.0}, {1.0, 0.0}};
    final double[][] objectives = {{0.0, 0.0}, {1.0, 1.0}};

    final FinalFront front = front(genes, objectives, new int[] {2, 1});

    assertEquals(0, front.size());
    assertEquals(0, front.promises().length);
    assertEquals(300, front.evaluations());
  }
}
