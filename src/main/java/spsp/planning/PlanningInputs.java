package spsp.planning;

import java.util.Arrays;
import spsp.study.RunRecord;

/**
 * What an approach hands the optimiser.
 *
 * <p>Arrays are shared, not copied: treat them as read-only.
 *
 * @param planEfforts the T point efforts the approach plans with (the estimates for the
 *     probabilistic approach), stored in the record for traceability; the evaluator does not need
 *     them, since overwork is normalised in every scenario
 * @param scenarioEfforts the S x T efforts the objectives are computed over (S = 1 for the
 *     deterministic approaches)
 * @param promise how the S values of a plan become its promise: {@link RunRecord#PROMISE_PLAN}
 *     (the plan's own values, S = 1) or {@link RunRecord#PROMISE_P90} (the P90 over the scenarios)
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

  /** S, the number of scenarios. */
  public int nScenarios() {
    return scenarioEfforts.length;
  }
}
