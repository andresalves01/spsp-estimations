package spsp.instance;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.ToDoubleFunction;
import spsp.data.Benchmark;
import spsp.data.Issue;

/**
 * A benchmark's scheduling structure plus, once built by {@link InstanceBuilder}, the issues bound
 * to its tasks and the employees' experience. An instance built by hand (the sanity check's) has
 * none of these. Arrays are not copied.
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

  /** Checks that the sizes agree and that the precedence graph has no cycle. */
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

  public OptionalLong seed() {
    return seed;
  }

  public String sourceProject() {
    return sourceProject;
  }

  public List<Issue> issues() {
    return issues;
  }

  public double[] experience() {
    return experience;
  }

  /** The tasks in an order that puts every task after its predecessors, level by level. */
  public int[] topologicalOrder() {
    return topologicalOrder;
  }

  public int nTasks() {
    return predecessors.length;
  }

  public int nEmployees() {
    return salaries.length;
  }

  public int nSkills() {
    return requiredSkills.length == 0 ? 0 : requiredSkills[0].length;
  }

  /** The regression estimate of each task's issue. */
  public double[] estimates() {
    return column(Issue::estimate);
  }

  /** The analogy estimate of each task's issue. */
  public double[] analogies() {
    return column(Issue::analogy);
  }

  /** The observed duration of each task's issue. Only the judging reads it. */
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
