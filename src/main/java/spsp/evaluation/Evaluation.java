package spsp.evaluation;

/**
 * What {@link Evaluator} returns: the cost and duration of P plans in S scenarios (P x S each), and
 * each plan's two violations (P x 2), which do not depend on the scenario.
 */
public record Evaluation(double[][] cost, double[][] duration, int[][] violations) {}
