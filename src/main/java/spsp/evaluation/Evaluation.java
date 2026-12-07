package spsp.evaluation;

/**
 * What {@link Evaluator} returns for P plans against S effort scenarios.
 *
 * @param cost P x S, the cost of each plan in each scenario
 * @param duration P x S, the project duration of each plan in each scenario, in business days
 * @param violations P x 2, each plan's {@link Evaluator#UNSTAFFED_TASKS} and {@link
 *     Evaluator#MISSING_SKILLS}; they do not depend on the scenario
 */
public record Evaluation(double[][] cost, double[][] duration, int[][] violations) {}
