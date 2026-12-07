package spsp.optimisation;

import java.util.Collections;
import org.uma.jmetal.problem.doubleproblem.impl.AbstractDoubleProblem;
import org.uma.jmetal.solution.doublesolution.DoubleSolution;
import spsp.evaluation.Evaluation;
import spsp.evaluation.Evaluator;
import spsp.instance.Instance;
import spsp.planning.PlanningInputs;
import spsp.study.Calibration;
import spsp.study.RunRecord;

/**
 * The SPSP as a jMetal problem.
 *
 * <p>Variables: E x T dedications in [0, 1] (gene i = employee i / T, task i % T). Objectives: the
 * promised cost and duration, both minimised: the plan's own values, or their P90 over the
 * scenarios for the probabilistic approach. Constraint: minus the number of violations, since
 * jMetal treats negative values as violated.
 *
 * <p>Not thread-safe: one problem per optimisation.
 */
public final class SpspProblem extends AbstractDoubleProblem {

  private static final long serialVersionUID = 1L;

  private final transient Evaluator evaluator;
  private final int nEmployees;
  private final int nTasks;
  private final double[][] scenarioEfforts;
  private final boolean p90;
  private int evaluations;

  public SpspProblem(final Instance instance, final PlanningInputs planning) {
    evaluator = new Evaluator(instance);
    nEmployees = instance.nEmployees();
    nTasks = instance.nTasks();
    if (planning.planEfforts().length != nTasks) {
      throw new IllegalArgumentException("the planning inputs must have one effort per task");
    }
    scenarioEfforts = planning.scenarioEfforts();
    p90 = RunRecord.PROMISE_P90.equals(planning.promise());
    final int nVariables = nEmployees * nTasks;
    numberOfObjectives(RunRecord.OBJECTIVES.size());
    numberOfConstraints(1);
    name("SPSP");
    variableBounds(
        Collections.nCopies(nVariables, 0.0), Collections.nCopies(nVariables, 1.0));
  }

  @Override
  public DoubleSolution evaluate(final DoubleSolution solution) {
    final double[][] plan = plan(solution);
    final Evaluation evaluation = evaluator.evaluate(plan, scenarioEfforts);
    solution.objectives()[0] = promise(evaluation.cost()[0]);
    solution.objectives()[1] = promise(evaluation.duration()[0]);
    final int[] violations = evaluation.violations()[0];
    solution.constraints()[0] =
        -(violations[Evaluator.UNSTAFFED_TASKS] + violations[Evaluator.MISSING_SKILLS]);
    evaluations++;
    return solution;
  }

  /** How many solutions this problem has evaluated. */
  public int evaluations() {
    return evaluations;
  }

  /** The solution's genes as an E x T plan (not yet rounded). */
  double[][] plan(final DoubleSolution solution) {
    final double[][] plan = new double[nEmployees][nTasks];
    for (int e = 0; e < nEmployees; e++) {
      for (int t = 0; t < nTasks; t++) {
        plan[e][t] = solution.variables().get(e * nTasks + t);
      }
    }
    return plan;
  }

  private double promise(final double[] values) {
    return p90 ? Calibration.linearQuantile(values, 0.9) : values[0];
  }
}
