package spsp.study;

import java.util.List;

/**
 * The record of one (benchmark instance, run, approach): what was planned, what NSGA-II found and
 * how its plans fared on the observed durations. One JSON file per record, written by {@link Json}
 * and kept by {@link RecordsStore}.
 *
 * <p>A record with status {@link #FAILED} has an empty front and its cause in {@code reason}: no
 * feasible plan ({@link #NO_FEASIBLE_PLAN}), or an exception, in which case {@code error} holds its
 * type, message and the innermost frames of its stack trace. Values that are not known are NaN in
 * Java and null in the JSON.
 *
 * @param schema the record schema the file was written with ({@link #SCHEMA} for new records)
 * @param benchmark the benchmark instance's name, for example {@code inst20-10-10-5}
 * @param run the run number
 * @param approach the planning approach ({@link spsp.planning.ApproachNames})
 * @param status {@link #OK} or {@link #FAILED}
 * @param reason why it failed, null when ok
 * @param seeds the run seed and the approach seed ({@link Seeds})
 * @param nEvals the evaluations requested and done
 * @param timing seconds spent optimising and in all
 * @param codeVersion the git commit that wrote it, with {@code -dirty} for uncommitted changes
 * @param createdAt when it was written, ISO 8601 with offset, to the second
 * @param instance the instance it planned
 * @param planning the planning inputs, null when the run failed before planning
 * @param objectives the objectives, in the order of every pair below ({@link #OBJECTIVES})
 * @param front the final front: plans as levels, their promises, realised values and ratios
 * @param coverage per objective, the share of plans whose realised value is at most the promise
 * @param error the exception it ended in, null otherwise
 */
public record RunRecord(
    int schema,
    String benchmark,
    int run,
    String approach,
    String status,
    String reason,
    RunSeeds seeds,
    Evaluations nEvals,
    Timing timing,
    String codeVersion,
    String createdAt,
    InstanceSummary instance,
    Planning planning,
    List<String> objectives,
    Front front,
    Coverage coverage,
    Failure error) {

  /** The record schema. 1: an earlier version's records; 2: the study's approach names. */
  public static final int SCHEMA = 2;

  public static final String OK = "ok";
  public static final String FAILED = "failed";
  public static final String NO_FEASIBLE_PLAN = "no feasible plan in the final population";

  /** The promise is the plan's own values (cost and duration under the plan efforts). */
  public static final String PROMISE_PLAN = "plan";

  /** The promise is the P90 over the scenarios (the probabilistic approach). */
  public static final String PROMISE_P90 = "p90";

  /** The objectives, minimised, in the order of every (cost, duration) pair of a record. */
  public static final List<String> OBJECTIVES = List.of("cost", "duration");

  /** The dedication levels: a stored level l is the dedication l / LEVELS. */
  public static final int LEVELS = 7;

  public RunRecord {
    objectives = List.copyOf(objectives);
  }

  public boolean isOk() {
    return OK.equals(status);
  }

  /** Whether the run ended in an exception (a grid runs such a record again). */
  public boolean endedInException() {
    return error != null;
  }

  /** The run seed and the approach seed, unsigned 32-bit values. */
  public record RunSeeds(long run, long approach) {}

  /** The NSGA-II evaluations requested and those done. */
  public record Evaluations(int requested, int done) {}

  /** Seconds spent optimising (NaN when it never ran) and in all. */
  public record Timing(double optimisationS, double totalS) {}

  /**
   * The instance planned: its size, the test source project its tasks are bound to, the bound
   * issues in task order, and each employee's experience and salary.
   */
  public record InstanceSummary(
      int nTasks,
      int nEmployees,
      String sourceProject,
      List<BoundIssue> issues,
      double[] experience,
      double[] salaries) {

    public InstanceSummary {
      issues = List.copyOf(issues);
    }

    /** What a record that failed before building its instance holds. */
    public static InstanceSummary empty() {
      return new InstanceSummary(0, 0, null, List.of(), new double[0], new double[0]);
    }
  }

  /**
   * One task's bound issue: its identity, the TCC's guess ({@code estimate}), the analogy and the
   * observed duration, in business days.
   */
  public record BoundIssue(
      int task,
      String id,
      String key,
      String project,
      String issueType,
      double estimate,
      double analogy,
      double observed) {}

  /**
   * What the approach handed the optimiser: {@code promise} ({@link #PROMISE_PLAN} or {@link
   * #PROMISE_P90}), the plan efforts (T) and the scenario efforts (S x T).
   */
  public record Planning(String promise, double[] planEfforts, double[][] scenarioEfforts) {}

  /**
   * The final front, P plans: each as integer dedication levels (E x T, 0 to {@link #LEVELS}), and
   * per plan its promised, realised and realised / promised (cost, duration).
   */
  public record Front(
      int size, int[][][] planLevels, double[][] promises, double[][] realised, double[][] ratio) {

    /** The front of a failed record. */
    public static Front empty() {
      return new Front(0, new int[0][][], new double[0][], new double[0][], new double[0][]);
    }

    /** Plan {@code index} as dedications (E x T), each level / {@link #LEVELS}. */
    public double[][] dedications(final int index) {
      final int[][] levels = planLevels[index];
      final double[][] dedications = new double[levels.length][];
      for (int e = 0; e < levels.length; e++) {
        dedications[e] = new double[levels[e].length];
        for (int t = 0; t < levels[e].length; t++) {
          dedications[e][t] = levels[e][t] / (double) LEVELS;
        }
      }
      return dedications;
    }

    /** One plan's dedications (E x T) as the nearest levels, ties to even. */
    public static int[][] levelsOf(final double[][] dedications) {
      final int[][] levels = new int[dedications.length][];
      for (int e = 0; e < dedications.length; e++) {
        levels[e] = new int[dedications[e].length];
        for (int t = 0; t < dedications[e].length; t++) {
          levels[e][t] = (int) Math.rint(dedications[e][t] * LEVELS);
        }
      }
      return levels;
    }
  }

  /** Per objective, the share of the front's plans whose realised value is at most the promise. */
  public record Coverage(double cost, double duration) {

    /** The coverage of a record with no front. */
    public static Coverage unknown() {
      return new Coverage(Double.NaN, Double.NaN);
    }
  }

  /** The exception a run ended in: its type, message and the innermost frames of its trace. */
  public record Failure(String type, String message, String traceback) {}
}
