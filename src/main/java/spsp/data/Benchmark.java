package spsp.data;

/**
 * One Málaga instance as stored in its {@code .conf} file. Salaries are monthly; the efforts, in
 * person-months, are only used by the sanity check. Arrays are not copied.
 */
public record Benchmark(
    String name,
    int[][] predecessors,
    boolean[][] requiredSkills,
    boolean[][] employeeSkills,
    double[] salaries,
    double[] efforts) {

  public int nTasks() {
    return predecessors.length;
  }

  public int nEmployees() {
    return salaries.length;
  }

  public int nSkills() {
    return requiredSkills.length == 0 ? 0 : requiredSkills[0].length;
  }
}
