package spsp.data;

/**
 * One Málaga benchmark instance (Alba and Chicano's generator, Chicano et al. 2011), as stored in
 * its {@code .conf} file. Read it with {@link Benchmarks}.
 *
 * <p>Arrays are shared, not copied: treat them as read-only. Being arrays, they make {@code equals}
 * compare identity.
 *
 * @param name the file name without {@code .conf}, such as {@code inst10-5-10-5}
 * @param predecessors for each task, its predecessors in ascending order ({@code graph.arc.*})
 * @param requiredSkills T x K, whether task j requires skill k
 * @param employeeSkills E x K, whether employee i has skill k
 * @param salaries E monthly salaries ({@code employee.<i>.salary})
 * @param efforts T synthetic efforts in person-months ({@code task.<j>.cost}), used only by the
 *     sanity check on the original instances
 */
public record Benchmark(
    String name,
    int[][] predecessors,
    boolean[][] requiredSkills,
    boolean[][] employeeSkills,
    double[] salaries,
    double[] efforts) {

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
}
