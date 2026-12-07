package spsp.planning;

import java.util.List;
import spsp.data.Issue;
import spsp.instance.Instance;

/**
 * A planning approach: what the optimiser uses as each task's effort, and what it
 * promises.
 *
 * <p>It may read the instance's structure, its bound issues' types and guesses, and the training
 * issues, but never the observed durations of the bound issues (those are for judging only). The
 * one exception is the oracle, a ceiling rather than a competitor.
 */
@FunctionalInterface
public interface Approach {

  /**
   * The planning inputs of one run.
   *
   * @param instance the instance to plan
   * @param training the training issues the approach learns from
   * @param seed the approach seed of the run ({@link spsp.study.Seeds#approachSeed}), for the
   *     approaches that draw
   */
  PlanningInputs plan(Instance instance, List<Issue> training, long seed);
}
