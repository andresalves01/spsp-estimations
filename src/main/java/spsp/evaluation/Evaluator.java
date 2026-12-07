package spsp.evaluation;

import java.util.Arrays;
import spsp.instance.Instance;

/**
 * The SPSP model of Chicano et al. (2011), with overwork normalised as in Minku et al. (2014).
 *
 * <p>A plan gives each employee's dedication to each task (E x T), rounded to the eight levels 0,
 * 1/7, ..., 1. It is simulated event by event (Minku et al. 2014, Algorithm 1): a task starts when
 * its predecessors end; while tasks run, an employee whose dedications add up to more than 1 has
 * them divided by that sum; a task progresses at the sum of its dedications; and the cost is salary
 * x dedication over time.
 *
 * <p>Overwork is repaired, so the only violations left are unstaffed tasks and required skills
 * nobody on the task has. An unstaffed task takes no time and costs nothing.
 *
 * <p>Safe to share between threads.
 */
public final class Evaluator {

  /** Dedications take the values k / LEVELS, k = 0..LEVELS. */
  public static final int LEVELS = 7;

  /** Index, in a row of {@link Evaluation#violations()}, of the number of unstaffed tasks. */
  public static final int UNSTAFFED_TASKS = 0;

  /** Index, in a row of {@link Evaluation#violations()}, of the uncovered required skills. */
  public static final int MISSING_SKILLS = 1;

  /** Tasks within this share of their effort finish together, so rounding does not split ties. */
  static final double FINISH_TOLERANCE = 1e-9;

  private final int nTasks;
  private final int nEmployees;
  private final int[] predecessorCount;
  private final int[][] successors;
  private final boolean[][] requiredSkills;
  private final boolean[][] employeeSkills;
  private final double[] salaries;

  /**
   * The instance gives the precedence graph, the skills and the salaries (per day of full-time
   * dedication). The efforts are passed to {@link #evaluate}.
   */
  public Evaluator(Instance instance) {
    final int[][] predecessors = instance.predecessors();
    nTasks = instance.nTasks();
    nEmployees = instance.nEmployees();
    predecessorCount = new int[nTasks];
    final int[] successorCount = new int[nTasks];
    for (int j = 0; j < nTasks; j++) {
      predecessorCount[j] = predecessors[j].length;
      for (final int p : predecessors[j]) {
        successorCount[p]++;
      }
    }
    successors = new int[nTasks][];
    for (int j = 0; j < nTasks; j++) {
      successors[j] = new int[successorCount[j]];
      successorCount[j] = 0;
    }
    for (int j = 0; j < nTasks; j++) {
      for (final int p : predecessors[j]) {
        successors[p][successorCount[p]++] = j;
      }
    }
    requiredSkills = instance.requiredSkills();
    employeeSkills = instance.employeeSkills();
    salaries = instance.salaries().clone();
  }

  /**
   * Scores P plans against S effort scenarios.
   *
   * @param plans P x E x T dedications in [0, 1], rounded here to the eight levels
   * @param efforts S x T effort scenarios, in days of one person full time
   */
  public Evaluation evaluate(double[][][] plans, double[][] efforts) {
    for (final double[] scenario : efforts) {
      if (scenario.length != nTasks) {
        throw new IllegalArgumentException("efforts must be S x T for this instance");
      }
    }
    final double[][] cost = new double[plans.length][];
    final double[][] duration = new double[plans.length][];
    final int[][] violations = new int[plans.length][];
    for (int p = 0; p < plans.length; p++) {
      final Evaluation one = evaluate(plans[p], efforts);
      cost[p] = one.cost()[0];
      duration[p] = one.duration()[0];
      violations[p] = one.violations()[0];
    }
    return new Evaluation(cost, duration, violations);
  }

  /** Scores one plan (P = 1). */
  public Evaluation evaluate(double[][] plan, double[][] efforts) {
    final Plan rounded = new Plan(plan);
    final Simulation simulation = new Simulation(rounded);
    final double[] cost = new double[efforts.length];
    final double[] duration = new double[efforts.length];
    for (int s = 0; s < efforts.length; s++) {
      if (efforts[s].length != nTasks) {
        throw new IllegalArgumentException("efforts must be S x T for this instance");
      }
      simulation.run(efforts[s]);
      cost[s] = simulation.cost;
      duration[s] = simulation.duration;
    }
    return new Evaluation(
        new double[][] {cost}, new double[][] {duration}, new int[][] {violations(rounded)});
  }

  /** Rounds a dedication in [0, 1] (clipped) to the nearest level k, so that it is k / LEVELS. */
  public static int level(double dedication) {
    return (int) Math.rint(Math.min(1.0, Math.max(0.0, dedication)) * LEVELS);
  }

  /** Unstaffed tasks, and (task, skill) pairs that no employee assigned to the task has. */
  private int[] violations(Plan plan) {
    int unstaffed = 0;
    int missing = 0;
    for (int t = 0; t < nTasks; t++) {
      if (plan.unstaffed(t)) {
        unstaffed++;
      }
      final boolean[] required = requiredSkills[t];
      for (int k = 0; k < required.length; k++) {
        if (required[k] && !covered(plan.staff[t], k)) {
          missing++;
        }
      }
    }
    final int[] violations = new int[2];
    violations[UNSTAFFED_TASKS] = unstaffed;
    violations[MISSING_SKILLS] = missing;
    return violations;
  }

  private boolean covered(int[] staff, int skill) {
    for (final int e : staff) {
      if (employeeSkills[e][skill]) {
        return true;
      }
    }
    return false;
  }

  /**
   * A plan rounded to levels, task by task: staff[t] are the employees with a nonzero level on t,
   * level[t][i] their levels and dedication[t][i] = level[t][i] / LEVELS.
   */
  private final class Plan {
    final int[][] staff;
    final int[][] level;
    final double[][] dedication;

    Plan(double[][] plan) {
      if (plan.length != nEmployees) {
        throw new IllegalArgumentException("a plan must be E x T for this instance");
      }
      final int[][] levels = new int[nEmployees][];
      final int[] staffCount = new int[nTasks];
      for (int e = 0; e < nEmployees; e++) {
        if (plan[e].length != nTasks) {
          throw new IllegalArgumentException("a plan must be E x T for this instance");
        }
        levels[e] = new int[nTasks];
        for (int t = 0; t < nTasks; t++) {
          levels[e][t] = level(plan[e][t]);
          if (levels[e][t] > 0) {
            staffCount[t]++;
          }
        }
      }
      staff = new int[nTasks][];
      level = new int[nTasks][];
      dedication = new double[nTasks][];
      for (int t = 0; t < nTasks; t++) {
        staff[t] = new int[staffCount[t]];
        level[t] = new int[staffCount[t]];
        dedication[t] = new double[staffCount[t]];
        int i = 0;
        for (int e = 0; e < nEmployees; e++) {
          if (levels[e][t] > 0) {
            staff[t][i] = e;
            level[t][i] = levels[e][t];
            dedication[t][i] = levels[e][t] / (double) LEVELS;
            i++;
          }
        }
      }
    }

    boolean unstaffed(int task) {
      return staff[task].length == 0;
    }
  }

  /**
   * Minku et al.'s (2014) Algorithm 1 for one plan, run once per scenario. Each step runs the ready
   * tasks until the next one finishes, so there are at most T steps. Loads are kept in whole
   * levels, where sums are exact.
   */
  private final class Simulation {
    private final Plan plan;
    /** scaleOf[l] = 1 / max(1, l / LEVELS), Minku's normalisation factor of a load of l levels. */
    private final double[] scaleOf;
    private final double[] remaining = new double[nTasks];
    private final double[] undoneAtFinish = new double[nTasks];
    private final double[] rate = new double[nTasks];
    private final int[] waiting = new int[nTasks];
    private final int[] released = new int[nTasks];
    /** running[0..nRunning-1], the running tasks, in no particular order. */
    private final int[] running = new int[nTasks];
    private final int[] load = new int[nEmployees];
    private final double[] scale = new double[nEmployees];
    private int nRunning;
    double duration;
    double cost;

    Simulation(Plan plan) {
      this.plan = plan;
      scaleOf = new double[LEVELS * nTasks + 1];
      for (int l = 0; l < scaleOf.length; l++) {
        scaleOf[l] = (double) LEVELS / Math.max(l, LEVELS);
      }
    }

    void run(double[] efforts) {
      final double[] remaining = this.remaining;
      final double[] rate = this.rate;
      final int[] running = this.running;
      Arrays.fill(load, 0);
      Arrays.fill(scale, 1.0);
      nRunning = 0;
      for (int t = 0; t < nTasks; t++) {
        // an unstaffed task has nothing to do: it takes no time and costs nothing
        remaining[t] = plan.unstaffed(t) ? 0.0 : efforts[t];
        undoneAtFinish[t] = FINISH_TOLERANCE * efforts[t];
        waiting[t] = predecessorCount[t];
        if (waiting[t] == 0) {
          start(t);
        }
      }
      double duration = 0.0;
      double cost = 0.0;
      int finished = 0;
      for (int stepIndex = 0; stepIndex < nTasks && nRunning > 0; stepIndex++) {
        double step = Double.POSITIVE_INFINITY;
        for (int r = 0; r < nRunning; r++) {
          rate[r] = rateOf(running[r]);
          step = Math.min(step, remaining[running[r]] / rate[r]);
        }
        duration += step;
        cost += paidPerDay() * (step / LEVELS);
        // ties within the tolerance finish in the same step
        int nReleased = 0;
        int r = 0;
        while (r < nRunning) {
          final int t = running[r];
          remaining[t] = Math.max(0.0, remaining[t] - rate[r] * step);
          if (remaining[t] <= undoneAtFinish[t]) {
            finished++;
            stop(r); // the last running task moves into r, and is examined next
            for (final int successor : successors[t]) {
              if (--waiting[successor] == 0) {
                released[nReleased++] = successor;
              }
            }
          } else {
            r++;
          }
        }
        for (int i = 0; i < nReleased; i++) {
          start(released[i]);
        }
      }
      if (finished < nTasks) {
        throw new IllegalStateException("the event loop left tasks unfinished after T steps");
      }
      this.duration = duration;
      this.cost = cost;
    }

    /** Sum of the task's normalised dedications (1 for an unstaffed task). */
    private double rateOf(int task) {
      final int[] staff = plan.staff[task];
      final double[] dedication = plan.dedication[task];
      double rate = staff.length == 0 ? 1.0 : 0.0;
      for (int i = 0; i < staff.length; i++) {
        rate += dedication[i] * scale[staff[i]];
      }
      return rate;
    }

    /**
     * Daily cost of the running tasks: salary x min(1, load) per employee, in levels (divide by
     * LEVELS).
     */
    private double paidPerDay() {
      double paid = 0.0;
      for (int e = 0; e < nEmployees; e++) {
        if (load[e] > 0) {
          paid += salaries[e] * Math.min(load[e], LEVELS);
        }
      }
      return paid;
    }

    private void start(int task) {
      running[nRunning++] = task;
      addLoad(task, 1);
    }

    /** Stops the running task at position r, moving the last running task (and rate) into r. */
    private void stop(int r) {
      final int task = running[r];
      final int last = --nRunning;
      running[r] = running[last];
      rate[r] = rate[last];
      addLoad(task, -1);
    }

    /** Adds (sign 1) or removes (sign -1) a task's levels from its staff's loads. */
    private void addLoad(int task, int sign) {
      final int[] staff = plan.staff[task];
      final int[] level = plan.level[task];
      for (int i = 0; i < staff.length; i++) {
        final int e = staff[i];
        load[e] += sign * level[i];
        scale[e] = scaleOf[load[e]];
      }
    }
  }
}
