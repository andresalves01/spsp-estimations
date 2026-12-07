package spsp.instance;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Random;
import java.util.TreeMap;
import spsp.data.Benchmark;
import spsp.data.Issue;
import spsp.data.TccData;

/**
 * Builds the instance of a (benchmark instance, run seed): its tasks bound to real test issues of
 * one source project, its employees' experience drawn from the study's experience values and
 * their salaries on the log curve.
 *
 * <p>Every draw comes from one {@link java.util.Random} seeded with the run seed.
 */
public final class InstanceBuilder {

  /**
   * The instance of a benchmark instance under a run seed.
   *
   * <p>The seed picks a source project uniformly among those with at least T test issues (sorted
   * by name), then draws T of its test issues (in id order) without replacement; the draw order
   * assigns them to tasks 0..T-1, ignoring required skills. The same generator then draws each
   * employee's experience, with replacement, from the study's experience values (sorted), and the
   * salary follows it through {@link #salaryCurve} over the benchmark instance's salary range.
   *
   * @throws IllegalArgumentException when no source project has T test issues, or there is no
   *     experience value to draw from
   */
  public static Instance build(final Benchmark benchmark, final long seed, final TccData data) {
    final Random random = new Random(seed);
    final int nTasks = benchmark.nTasks();

    final Map<String, List<Issue>> byProject = new TreeMap<>();
    data.test().stream()
        .sorted(Comparator.comparing(Issue::id))
        .forEach(
            issue -> byProject.computeIfAbsent(issue.project(), p -> new ArrayList<>()).add(issue));
    final List<String> eligible =
        byProject.entrySet().stream()
            .filter(entry -> entry.getValue().size() >= nTasks)
            .map(Map.Entry::getKey)
            .toList();
    if (eligible.isEmpty()) {
      throw new IllegalArgumentException("no source project has " + nTasks + " test issues");
    }
    final String project = eligible.get(random.nextInt(eligible.size()));
    final List<Issue> candidates = byProject.get(project);
    final int[] permutation = permutation(candidates.size(), random);
    final List<Issue> issues = new ArrayList<>(nTasks);
    for (int task = 0; task < nTasks; task++) {
      issues.add(candidates.get(permutation[task]));
    }

    if (data.experience().length == 0) {
      throw new IllegalArgumentException(
          "no experience values to draw employees' experience from");
    }
    final double[] pool = data.experience().clone();
    Arrays.sort(pool);
    final double[] experience = new double[benchmark.nEmployees()];
    for (int i = 0; i < experience.length; i++) {
      experience[i] = pool[random.nextInt(pool.length)];
    }
    final double[] salaries = benchmark.salaries();
    final double[] curve =
        salaryCurve(
            experience,
            Arrays.stream(salaries).min().orElseThrow(),
            Arrays.stream(salaries).max().orElseThrow());

    return new Instance(
        benchmark.name(),
        benchmark.predecessors(),
        benchmark.requiredSkills(),
        benchmark.employeeSkills(),
        curve,
        OptionalLong.of(seed),
        project,
        issues,
        experience);
  }

  /**
   * Salary concave in experience (after Mincer 1974), mapped onto [sMin, sMax]:
   *
   * <pre>sMin + (sMax - sMin) * (ln(1+L) - ln(1+L_min)) / (ln(1+L_max) - ln(1+L_min)),</pre>
   *
   * <p>with L_min and L_max the least and most experience among the given employees. If all have
   * the same experience, the curve is undefined and every one gets the middle of the range.
   */
  public static double[] salaryCurve(
      final double[] experience, final double sMin, final double sMax) {
    final double[] log = Arrays.stream(experience).map(Math::log1p).toArray();
    final double low = Arrays.stream(log).min().orElseThrow();
    final double high = Arrays.stream(log).max().orElseThrow();
    if (high == low) {
      final double[] middle = new double[log.length];
      Arrays.fill(middle, (sMin + sMax) / 2);
      return middle;
    }
    return Arrays.stream(log)
        .map(value -> sMin + (sMax - sMin) * (value - low) / (high - low))
        .toArray();
  }

  /** A uniform permutation of 0..n-1 (Fisher-Yates, from the last position down). */
  private static int[] permutation(final int n, final Random random) {
    final int[] order = new int[n];
    for (int i = 0; i < n; i++) {
      order[i] = i;
    }
    for (int i = n - 1; i > 0; i--) {
      final int j = random.nextInt(i + 1);
      final int swap = order[i];
      order[i] = order[j];
      order[j] = swap;
    }
    return order;
  }

  private InstanceBuilder() {}
}
