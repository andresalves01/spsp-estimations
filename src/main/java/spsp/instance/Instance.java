package spsp.instance;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.ToDoubleFunction;
import spsp.data.Benchmark;
import spsp.data.Issue;

/**
 * The scheduling structure of a benchmark instance plus, once built by {@link InstanceBuilder},
 * the real test issues its tasks are bound to and its employees' experience.
 *
 * <p>Tasks are indexed 0..T-1 and employees 0..E-1. {@code requiredSkills} is T x K and {@code
 * employeeSkills} is E x K (K, the benchmark instance's number of skills). An instance built by
 * hand, such as the original Málaga instance of the sanity check, has no seed, no source project,
 * no bound issues and no experience, and keeps the salaries it is given.
 *
 * <p>Arrays are shared, not copied: treat them as read-only.
 */
public final class Instance {

  private final String benchmark;
  private final int[][] predecessors;
  private final boolean[][] requiredSkills;
  private final boolean[][] employeeSkills;
  private final double[] salaries;
  private final OptionalLong seed;
  private final String sourceProject;
  private final List<Issue> issues;
  private final double[] experience;
  private final int[] topologicalOrder;

  /**
   * An instance with every field.
   *
   * @param seed the run seed it was built from, if any
   * @param sourceProject the test source project its tasks are bound to, or null
   * @param issues one bound issue per task in task order, or none for an instance built by hand
   * @param experience each employee's total lines of code, or null for an instance
   *     built by hand
   * @throws IllegalArgumentException when the sizes disagree or the precedence graph has a cycle
   */
  public Instance(
      final String benchmark,
      final int[][] predecessors,
      final boolean[][] requiredSkills,
      final boolean[][] employeeSkills,
      final double[] salaries,
      final OptionalLong seed,
      final String sourceProject,
      final List<Issue> issues,
      final double[] experience) {
    this.benchmark = benchmark;
    this.predecessors = predecessors;
    this.requiredSkills = requiredSkills;
    this.employeeSkills = employeeSkills;
    this.salaries = salaries;
    this.seed = seed;
    this.sourceProject = sourceProject;
    this.issues = List.copyOf(issues);
    this.experience = experience;
    if (requiredSkills.length != predecessors.length) {
      throw new IllegalArgumentException("requiredSkills must have one row per task");
    }
    final int nSkills = requiredSkills.length == 0 ? 0 : requiredSkills[0].length;
    if (employeeSkills.length != salaries.length
        || Arrays.stream(employeeSkills).anyMatch(row -> row.length != nSkills)) {
      throw new IllegalArgumentException(
          "employeeSkills must be E x K, matching salaries and requiredSkills");
    }
    if (!this.issues.isEmpty() && this.issues.size() != predecessors.length) {
      throw new IllegalArgumentException("an instance binds exactly one issue per task");
    }
    if (experience != null && experience.length != salaries.length) {
      throw new IllegalArgumentException("experience must hold one value per employee");
    }
    this.topologicalOrder = topologicalOrder(predecessors);
  }

  /** An instance built by hand: the benchmark instance's structure with the given salaries. */
  public Instance(
      final String benchmark,
      final int[][] predecessors,
      final boolean[][] requiredSkills,
      final boolean[][] employeeSkills,
      final double[] salaries) {
    this(
        benchmark,
        predecessors,
        requiredSkills,
        employeeSkills,
        salaries,
        OptionalLong.empty(),
        null,
        List.of(),
        null);
  }

  /** The benchmark instance as it is, with its own salaries (the sanity check's instance). */
  public static Instance of(final Benchmark benchmark) {
    return new Instance(
        benchmark.name(),
        benchmark.predecessors(),
        benchmark.requiredSkills(),
        benchmark.employeeSkills(),
        benchmark.salaries());
  }

  /** The same instance with other bound issues, one per task. */
  public Instance withIssues(final List<Issue> otherIssues) {
    return new Instance(
        benchmark,
        predecessors,
        requiredSkills,
        employeeSkills,
        salaries,
        seed,
        sourceProject,
        otherIssues,
        experience);
  }

  /** The benchmark instance's name, such as {@code inst10-5-10-5}. */
  public String benchmark() {
    return benchmark;
  }

  /** For each task, its predecessors in ascending order. */
  public int[][] predecessors() {
    return predecessors;
  }

  /** T x K, whether task j requires skill k. */
  public boolean[][] requiredSkills() {
    return requiredSkills;
  }

  /** E x K, whether employee i has skill k. */
  public boolean[][] employeeSkills() {
    return employeeSkills;
  }

  /** E monthly salaries. */
  public double[] salaries() {
    return salaries;
  }

  /** The run seed the instance was built from; empty for an instance built by hand. */
  public OptionalLong seed() {
    return seed;
  }

  /** The test source project the tasks are bound to; null for an instance built by hand. */
  public String sourceProject() {
    return sourceProject;
  }

  /** The bound issue of each task, in task order; empty for an instance built by hand. */
  public List<Issue> issues() {
    return issues;
  }

  /** Each employee's total lines of code; null for an instance built by hand. */
  public double[] experience() {
    return experience;
  }

  /** The tasks in an order that puts every task after its predecessors, level by level. */
  public int[] topologicalOrder() {
    return topologicalOrder;
  }

  /** T, the number of tasks. */
  public int nTasks() {
    return predecessors.length;
  }

  /** E, the number of employees. */
  public int nEmployees() {
    return salaries.length;
  }

  /** K, the number of skills. */
  public int nSkills() {
    return requiredSkills.length == 0 ? 0 : requiredSkills[0].length;
  }

  /** The regression base guess (the TCC's estimate) of each task's bound issue, length T. */
  public double[] estimates() {
    return column(Issue::estimate);
  }

  /** The analogy base guess of each task's bound issue, length T. */
  public double[] analogies() {
    return column(Issue::analogy);
  }

  /** The observed duration of each task's bound issue, length T. Only judging may read it. */
  public double[] observed() {
    return column(Issue::observed);
  }

  private double[] column(final ToDoubleFunction<Issue> value) {
    return issues.stream().mapToDouble(value).toArray();
  }

  /** Kahn's algorithm, taking the ready tasks of each round in ascending order. */
  private static int[] topologicalOrder(final int[][] predecessors) {
    final int nTasks = predecessors.length;
    final int[] waitingFor = new int[nTasks];
    final List<List<Integer>> successors = new ArrayList<>(nTasks);
    for (int j = 0; j < nTasks; j++) {
      successors.add(new ArrayList<>());
    }
    for (int j = 0; j < nTasks; j++) {
      for (final int p : predecessors[j]) {
        if (p < 0 || p >= nTasks) {
          throw new IllegalArgumentException("task " + j + " has an unknown predecessor " + p);
        }
        successors.get(p).add(j);
        waitingFor[j]++;
      }
    }
    final int[] order = new int[nTasks];
    final boolean[] placed = new boolean[nTasks];
    int done = 0;
    while (done < nTasks) {
      final List<Integer> ready = new ArrayList<>();
      for (int j = 0; j < nTasks; j++) {
        if (!placed[j] && waitingFor[j] == 0) {
          ready.add(j);
        }
      }
      if (ready.isEmpty()) {
        throw new IllegalArgumentException("the task precedence graph has a cycle");
      }
      for (final int j : ready) {
        placed[j] = true;
        order[done++] = j;
      }
      for (final int j : ready) {
        for (final int s : successors.get(j)) {
          waitingFor[s]--;
        }
      }
    }
    return order;
  }
}
