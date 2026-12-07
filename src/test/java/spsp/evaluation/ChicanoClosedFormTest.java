package spsp.evaluation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import spsp.instance.Instance;

/**
 * With no overwork, the event loop gives Chicano et al.'s (2011) closed form (Eqs. 10-13),
 * computed here independently on random instances and plans.
 */
class ChicanoClosedFormTest {

  @Test
  void aPlanWithoutOverworkGetsExactlyChicanosClosedFormDurationAndCost() {
    final Random rng = new Random(2026);
    int checked = 0;
    for (int round = 0; round < 40; round++) {
      final int nTasks = 3 + rng.nextInt(9);
      final int nEmployees = 2 + rng.nextInt(4);
      final RandomInstance instance = new RandomInstance(rng, nTasks, nEmployees);
      final double[][] efforts = efforts(rng, 3, nTasks);
      final List<double[][]> free = new ArrayList<>();
      final List<double[][]> expected = new ArrayList<>(); // per plan: [duration[S], cost[S]]
      for (int p = 0; p < 300; p++) {
        final double[][] plan = instance.sparsePlan(rng, 0.3);
        final double[][] reference = new double[3][efforts.length];
        boolean noOverwork = true;
        for (int s = 0; s < efforts.length; s++) {
          final double[] closed = instance.closedForm(plan, efforts[s]);
          reference[0][s] = closed[0];
          reference[1][s] = closed[1];
          noOverwork &= closed[2] == 0.0;
        }
        if (noOverwork) {
          free.add(plan);
          expected.add(reference);
        }
      }
      if (free.isEmpty()) {
        continue;
      }

      final Evaluation result =
          instance.evaluator.evaluate(free.toArray(new double[0][][]), efforts);

      for (int p = 0; p < free.size(); p++) {
        EvaluatorTest.assertClose(
            new double[][] {expected.get(p)[0]}, new double[][] {result.duration()[p]}, 1e-9);
        EvaluatorTest.assertClose(
            new double[][] {expected.get(p)[1]}, new double[][] {result.cost()[p]}, 1e-9);
      }
      checked += free.size();
    }
    assertTrue(checked > 100, "only " + checked + " plans without overwork");
  }

  @Test
  void withOverworkAPlanIsNeverShorterThanChicanosClosedForm() {
    // normalised dedications never exceed the genes, so no task ends earlier than in the closed
    // form
    final Random rng = new Random(7);
    boolean anyLonger = false;
    for (int round = 0; round < 20; round++) {
      final RandomInstance instance = new RandomInstance(rng, 8, 3);
      final double[][] efforts = efforts(rng, 2, 8);
      final double[][][] plans = new double[50][][];
      for (int p = 0; p < plans.length; p++) {
        plans[p] = instance.sparsePlan(rng, 1.0);
      }

      final Evaluation result = instance.evaluator.evaluate(plans, efforts);

      for (int p = 0; p < plans.length; p++) {
        for (int s = 0; s < efforts.length; s++) {
          final double closed = instance.closedForm(plans[p], efforts[s])[0];
          final double duration = result.duration()[p][s];
          assertTrue(duration >= closed * (1 - 1e-9), duration + " < " + closed);
          anyLonger |= duration > closed * (1 + 1e-6);
        }
      }
    }
    assertTrue(anyLonger);
  }

  private static double[][] efforts(Random rng, int nScenarios, int nTasks) {
    final double[][] efforts = new double[nScenarios][nTasks];
    for (final double[] scenario : efforts) {
      for (int t = 0; t < nTasks; t++) {
        scenario[t] = 0.5 + 19.5 * rng.nextDouble();
      }
    }
    return efforts;
  }

  /** A random precedence graph (each earlier task a predecessor with probability 1/4). */
  private static final class RandomInstance {
    final int[][] predecessors;
    final double[] salaries;
    final Evaluator evaluator;

    RandomInstance(Random rng, int nTasks, int nEmployees) {
      predecessors = new int[nTasks][];
      for (int j = 0; j < nTasks; j++) {
        final List<Integer> preds = new ArrayList<>();
        for (int p = 0; p < j; p++) {
          if (rng.nextDouble() < 0.25) {
            preds.add(p);
          }
        }
        predecessors[j] = preds.stream().mapToInt(Integer::intValue).toArray();
      }
      salaries = new double[nEmployees];
      for (int e = 0; e < nEmployees; e++) {
        salaries[e] = 1000 + 2000 * rng.nextDouble();
      }
      final boolean[][] required = new boolean[nTasks][];
      for (int j = 0; j < nTasks; j++) {
        required[j] = new boolean[] {true};
      }
      final boolean[][] skills = new boolean[nEmployees][];
      for (int e = 0; e < nEmployees; e++) {
        skills[e] = new boolean[] {true};
      }
      evaluator =
          new Evaluator(new Instance("random", predecessors, required, skills, salaries));
    }

    /**
     * A plan on the levels where each gene is kept with probability {@code density}; employee 0
     * works at least 1/7 on every task, so every task is staffed.
     */
    double[][] sparsePlan(Random rng, double density) {
      final double[][] plan = new double[salaries.length][predecessors.length];
      for (int e = 0; e < plan.length; e++) {
        for (int t = 0; t < plan[e].length; t++) {
          final double gene = rng.nextDouble();
          final double kept = rng.nextDouble() < density ? gene : 0.0;
          plan[e][t] = Math.rint(kept * Evaluator.LEVELS) / Evaluator.LEVELS;
        }
      }
      for (int t = 0; t < plan[0].length; t++) {
        plan[0][t] = Math.max(plan[0][t], 1.0 / Evaluator.LEVELS);
      }
      return plan;
    }

    /**
     * The evaluator without overwork normalisation, for one plan (E x T, on the levels) and one
     * effort vector: {duration, cost, Chicano et al.'s (2011) overwork}.
     */
    double[] closedForm(double[][] x, double[] efforts) {
      final int nTasks = predecessors.length;
      final double[] taskDuration = new double[nTasks];
      for (int t = 0; t < nTasks; t++) {
        double team = 0.0;
        for (final double[] row : x) {
          team += row[t];
        }
        taskDuration[t] = team > 0 ? efforts[t] / team : 0.0;
      }
      // tasks are numbered so that predecessors come first
      final double[] start = new double[nTasks];
      final double[] end = new double[nTasks];
      double duration = 0.0;
      for (int t = 0; t < nTasks; t++) {
        for (final int p : predecessors[t]) {
          start[t] = Math.max(start[t], end[p]);
        }
        end[t] = start[t] + taskDuration[t];
        duration = Math.max(duration, end[t]);
      }
      double cost = 0.0;
      for (int e = 0; e < x.length; e++) {
        for (int t = 0; t < nTasks; t++) {
          cost += salaries[e] * x[e][t] * taskDuration[t];
        }
      }
      final double[] times = new double[2 * nTasks];
      System.arraycopy(start, 0, times, 0, nTasks);
      System.arraycopy(end, 0, times, nTasks, nTasks);
      Arrays.sort(times);
      double overwork = 0.0;
      for (int i = 0; i + 1 < times.length; i++) {
        final double mid = (times[i] + times[i + 1]) / 2;
        for (final double[] row : x) {
          double load = 0.0;
          for (int t = 0; t < nTasks; t++) {
            if (start[t] <= mid && mid < end[t]) {
              load += row[t];
            }
          }
          overwork += Math.max(0.0, load - 1.0) * (times[i + 1] - times[i]);
        }
      }
      return new double[] {duration, cost, overwork};
    }
  }
}
