package spsp.planning;

import java.util.List;
import spsp.data.Issue;
import spsp.instance.Instance;

/**
 * A planning approach: the effort the optimiser uses for each task, and what it promises. Only the
 * oracle may read the observed durations of the tasks' issues.
 */
@FunctionalInterface
public interface Approach {

  /** The planning inputs of one run; {@code seed} is used by the approaches that draw. */
  PlanningInputs plan(Instance instance, List<Issue> training, long seed);
}
