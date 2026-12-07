package spsp.planning;

import java.util.Arrays;
import spsp.study.RunRecord;

/**
 * What an approach hands the optimiser: the efforts it plans with, the S x T effort scenarios the
 * objectives are computed on (S = 1 except for the probabilistic approach), and how a plan's S
 * values become its promise. Arrays are not copied.
 */
public record PlanningInputs(double[] planEfforts, double[][] scenarioEfforts, String promise) {

  public PlanningInputs {
    final int nTasks = planEfforts.length;
    if (scenarioEfforts.length == 0
        || Arrays.stream(scenarioEfforts).anyMatch(row -> row.length != nTasks)) {
      throw new IllegalArgumentException(
          "scenarioEfforts must be S x T, with S > 0 and T = planEfforts.length");
    }
    if (!RunRecord.PROMISE_PLAN.equals(promise) && !RunRecord.PROMISE_P90.equals(promise)) {
      throw new IllegalArgumentException("unknown promise rule '" + promise + "'");
    }
    if (RunRecord.PROMISE_PLAN.equals(promise) && scenarioEfforts.length != 1) {
      throw new IllegalArgumentException("a plan promise needs exactly one scenario");
    }
  }

  /** Planning with fixed efforts, promising the plan's own values. */
  public static PlanningInputs deterministic(final double[] planEfforts) {
    return new PlanningInputs(
        planEfforts, new double[][] {planEfforts.clone()}, RunRecord.PROMISE_PLAN);
  }

  public int nScenarios() {
    return scenarioEfforts.length;
  }
}
