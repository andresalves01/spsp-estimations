package spsp.planning;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import spsp.data.Issue;
import spsp.data.TccData;
import spsp.instance.Instance;
import spsp.study.RunRecord;

/**
 * The registry of planning approaches, keyed by {@link ApproachNames}: the three base guesses,
 * the probabilistic extra and the oracle, the ceiling.
 */
public final class Approaches {

  /** The probabilistic approach's scenarios per run. */
  public static final int N_SCENARIOS = 100;

  /** Issue types with too few training issues for a pool of their own: they use all factors. */
  public static final Set<String> POOLED_TYPES = Set.of("Unknown", "Wish", "Test");

  private static final Map<String, Approach> REGISTRY = new LinkedHashMap<>();

  static {
    REGISTRY.put(ApproachNames.CONSTANT, Approaches::constant);
    REGISTRY.put(ApproachNames.ANALOGY, Approaches::analogy);
    REGISTRY.put(ApproachNames.REGRESSION, Approaches::regression);
    REGISTRY.put(ApproachNames.PROBABILISTIC, Approaches::probabilistic);
    REGISTRY.put(ApproachNames.ORACLE, Approaches::oracle);
  }

  /**
   * The approach of a name.
   *
   * @throws IllegalArgumentException for an unknown name
   */
  public static Approach get(final String name) {
    final Approach approach = REGISTRY.get(name);
    if (approach == null) {
      throw new IllegalArgumentException(
          "unknown approach '" + name + "'; known: " + REGISTRY.keySet());
    }
    return approach;
  }

  /** Every registered approach's name, in the order of {@link ApproachNames#ALL}. */
  public static List<String> names() {
    return List.copyOf(REGISTRY.keySet());
  }

  /**
   * Whether an approach is a ceiling (the oracle): it reads the observed durations, is no
   * competitor, and a grid runs it only when named.
   */
  public static boolean isCeiling(final String name) {
    get(name);
    return ApproachNames.CEILINGS.contains(name);
  }

  /** Plans every task with the median observed duration of the training issues. */
  public static PlanningInputs constant(
      final Instance instance, final List<Issue> training, final long seed) {
    final double[] efforts = new double[instance.nTasks()];
    Arrays.fill(efforts, TccData.median(training.stream().mapToDouble(Issue::observed).toArray()));
    return PlanningInputs.deterministic(efforts);
  }

  /**
   * Plans every task with the analogy base guess of its bound issue, at factor 1. The
   * fallback for issues without an analogy (the training median) is filled by {@link TccData}.
   */
  public static PlanningInputs analogy(
      final Instance instance, final List<Issue> training, final long seed) {
    return PlanningInputs.deterministic(instance.analogies());
  }

  /** Plans every task with the TCC's guess (the Início linear estimate) of its bound issue. */
  public static PlanningInputs regression(
      final Instance instance, final List<Issue> training, final long seed) {
    return PlanningInputs.deterministic(instance.estimates());
  }

  /**
   * Plans with the estimates and promises the P90 over {@link #N_SCENARIOS} scenarios: each task's
   * error factors are drawn, with replacement, from the training error factors of its issue type,
   * and a scenario's effort is estimate x factor.
   *
   * <p>Unknown, Wish and Test use the pooled training factors ({@link #POOLED_TYPES}); so does a
   * type with no training issue (the data has none). The draws come from one {@link
   * Random} seeded with the approach seed, task by task, once per run: every evaluation of the run
   * shares the scenarios.
   */
  public static PlanningInputs probabilistic(
      final Instance instance, final List<Issue> training, final long seed) {
    final Map<String, double[]> byType = new TreeMap<>();
    for (final String type :
        training.stream().map(Issue::issueType).collect(Collectors.toCollection(TreeSet::new))) {
      if (!POOLED_TYPES.contains(type)) {
        byType.put(
            type,
            training.stream()
                .filter(issue -> issue.issueType().equals(type))
                .mapToDouble(Approaches::errorFactor)
                .toArray());
      }
    }
    final double[] pooled = training.stream().mapToDouble(Approaches::errorFactor).toArray();

    final Random random = new Random(seed);
    final double[] estimates = instance.estimates();
    final double[][] scenarios = new double[N_SCENARIOS][instance.nTasks()];
    for (int task = 0; task < instance.nTasks(); task++) {
      final double[] pool = byType.getOrDefault(instance.issues().get(task).issueType(), pooled);
      for (int s = 0; s < N_SCENARIOS; s++) {
        scenarios[s][task] = estimates[task] * pool[random.nextInt(pool.length)];
      }
    }
    return new PlanningInputs(estimates, scenarios, RunRecord.PROMISE_P90);
  }

  /** A training issue's error factor: observed duration over the TCC's estimate. */
  private static double errorFactor(final Issue issue) {
    return issue.observed() / issue.estimate();
  }

  /**
   * Plans every task with the observed duration of its bound issue, at factor 1.
   *
   * <p>The only approach that reads the observed durations: the ceiling of what planning could
   * achieve, never a competitor. Its promises equal its realised outcomes.
   */
  public static PlanningInputs oracle(
      final Instance instance, final List<Issue> training, final long seed) {
    return PlanningInputs.deterministic(instance.observed());
  }

  private Approaches() {}
}
