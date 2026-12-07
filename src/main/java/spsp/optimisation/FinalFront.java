package spsp.optimisation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import spsp.evaluation.Evaluator;

/**
 * The plans an optimisation returns: the feasible, non-dominated plans of the last
 * population, distinct after rounding to the eight levels, sorted by cost then duration (then by
 * their levels in lexicographic order).
 *
 * @param planLevels P x E x T, each plan's dedications as levels 0 to {@link Evaluator#LEVELS}
 * @param promises P x 2, each plan's promised cost and duration (the objectives it was scored on)
 * @param evaluations how many solutions the optimisation evaluated
 */
public record FinalFront(int[][][] planLevels, double[][] promises, int evaluations) {

  /** P, the number of plans; 0 when the last population held no feasible plan. */
  public int size() {
    return planLevels.length;
  }

  /** Plan {@code index} as dedications (E x T), each level / {@link Evaluator#LEVELS}. */
  public double[][] dedications(final int index) {
    final int[][] levels = planLevels[index];
    final double[][] dedications = new double[levels.length][];
    for (int e = 0; e < levels.length; e++) {
      dedications[e] = new double[levels[e].length];
      for (int t = 0; t < levels[e].length; t++) {
        dedications[e][t] = levels[e][t] / (double) Evaluator.LEVELS;
      }
    }
    return dedications;
  }

  /**
   * The final front of a population.
   *
   * @param genes P x (E x T) dedications in [0, 1], gene i = employee i / T, task i % T
   * @param objectives P x 2, cost and duration (both minimised)
   * @param violations P, each solution's summed violations (0 = feasible)
   */
  public static FinalFront of(
      final int nEmployees,
      final int nTasks,
      final double[][] genes,
      final double[][] objectives,
      final int[] violations,
      final int evaluations) {
    final List<Integer> feasible = new ArrayList<>();
    for (int p = 0; p < genes.length; p++) {
      if (violations[p] == 0) {
        feasible.add(p);
      }
    }
    final List<Plan> plans = new ArrayList<>();
    for (final int p : feasible) {
      if (feasible.stream().noneMatch(q -> dominates(objectives[q], objectives[p]))) {
        final Plan plan = new Plan(levels(genes[p], nEmployees, nTasks), objectives[p], nTasks);
        if (plans.stream().noneMatch(kept -> Arrays.equals(kept.flat, plan.flat))) {
          plans.add(plan);
        }
      }
    }
    plans.sort(
        Comparator.<Plan>comparingDouble(plan -> plan.promise[0])
            .thenComparingDouble(plan -> plan.promise[1])
            .thenComparing((a, b) -> Arrays.compare(a.flat, b.flat)));
    return new FinalFront(
        plans.stream().map(Plan::levels).toArray(int[][][]::new),
        plans.stream().map(plan -> plan.promise.clone()).toArray(double[][]::new),
        evaluations);
  }

  /** Whether {@code a} is at most {@code b} in every objective and less in one (minimising). */
  private static boolean dominates(final double[] a, final double[] b) {
    boolean better = false;
    for (int i = 0; i < a.length; i++) {
      if (a[i] > b[i]) {
        return false;
      }
      better |= a[i] < b[i];
    }
    return better;
  }

  private static int[] levels(final double[] genes, final int nEmployees, final int nTasks) {
    if (genes.length != nEmployees * nTasks) {
      throw new IllegalArgumentException("a solution must have E x T genes");
    }
    final int[] levels = new int[genes.length];
    for (int i = 0; i < genes.length; i++) {
      levels[i] = Evaluator.level(genes[i]);
    }
    return levels;
  }

  /** A plan of the front: its levels in gene order (E x T row-major) and its promise. */
  private record Plan(int[] flat, double[] promise, int nTasks) {

    int[][] levels() {
      final int[][] levels = new int[flat.length / nTasks][];
      for (int e = 0; e < levels.length; e++) {
        levels[e] = Arrays.copyOfRange(flat, e * nTasks, (e + 1) * nTasks);
      }
      return levels;
    }
  }
}
