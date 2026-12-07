package spsp.data;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

/**
 * Reads the Málaga benchmark instances: the 18 group-2 ones of the study in {@code
 * data/instances/}, and the four original group-1 ones of Chicano et al. (2011), Figs. 2-5, in
 * {@code data/instances/chicano-2011-figures/}, for the sanity check only.
 *
 * <p>The files are Java properties: {@code task.number}, {@code employee.number}, {@code
 * skill.number}, {@code task.<j>.cost}, {@code task.<j>.skill.number}, {@code task.<j>.skill.<n>},
 * {@code employee.<i>.salary}, {@code employee.<i>.skill.*} and {@code graph.arc.<n>=<from> <to>}.
 */
public final class Benchmarks {

  private static final String SUFFIX = ".conf";

  /** The names of the 18 group-2 benchmark instances, sorted. */
  public static List<String> names() {
    return namesIn(Repo.instancesDir());
  }

  /** The names of the original group-1 instances of the sanity check, sorted. */
  public static List<String> originalNames() {
    return namesIn(Repo.originalInstancesDir());
  }

  /**
   * A group-2 benchmark instance by name (such as {@code inst10-5-10-5}), or any {@code .conf} file
   * by its path.
   *
   * @throws IllegalArgumentException when there is no such instance
   */
  public static Benchmark load(final String nameOrPath) {
    return read(resolve(nameOrPath, Repo.instancesDir()));
  }

  /** An original group-1 instance by name (such as {@code inst10-5-5}). */
  public static Benchmark loadOriginal(final String name) {
    return read(resolve(name, Repo.originalInstancesDir()));
  }

  /** The instance's name: a file's name without {@code .conf}, or the name itself. */
  public static String nameOf(final String nameOrPath) {
    final String file = Path.of(nameOrPath).getFileName().toString();
    return file.endsWith(SUFFIX) ? file.substring(0, file.length() - SUFFIX.length()) : file;
  }

  /** The {@code .conf} file a name or path stands for. */
  public static Path resolve(final String nameOrPath, final Path directory) {
    final Path path = Path.of(nameOrPath);
    if (nameOrPath.endsWith(SUFFIX) && Files.isRegularFile(path)) {
      return path;
    }
    final Path candidate = directory.resolve(nameOf(nameOrPath) + SUFFIX);
    if (!Files.isRegularFile(candidate)) {
      throw new IllegalArgumentException(
          "no benchmark instance '" + nameOrPath + "' (looked for " + candidate + ")");
    }
    return candidate;
  }

  /** Parses one {@code .conf} file. */
  public static Benchmark read(final Path file) {
    final Properties kv = new Properties();
    try (Reader reader = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) {
      kv.load(reader);
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
    final int nTasks = integer(kv, "task.number");
    final int nEmployees = integer(kv, "employee.number");
    final int nSkills = integer(kv, "skill.number");

    final List<List<Integer>> predecessors = new ArrayList<>();
    for (int j = 0; j < nTasks; j++) {
      predecessors.add(new ArrayList<>());
    }
    final int nArcs = integer(kv, "graph.arc.number");
    for (int a = 0; a < nArcs; a++) {
      final String[] ends = string(kv, "graph.arc." + a).trim().split("\\s+");
      predecessors.get(Integer.parseInt(ends[1])).add(Integer.parseInt(ends[0]));
    }
    final int[][] sortedPredecessors =
        predecessors.stream()
            .map(p -> p.stream().mapToInt(Integer::intValue).sorted().toArray())
            .toArray(int[][]::new);

    final double[] salaries = new double[nEmployees];
    for (int i = 0; i < nEmployees; i++) {
      salaries[i] = Double.parseDouble(string(kv, "employee." + i + ".salary"));
    }
    final double[] efforts = new double[nTasks];
    for (int j = 0; j < nTasks; j++) {
      efforts[j] = Double.parseDouble(string(kv, "task." + j + ".cost"));
    }
    return new Benchmark(
        nameOf(file.toString()),
        sortedPredecessors,
        skills(kv, "task", nTasks, nSkills),
        skills(kv, "employee", nEmployees, nSkills),
        salaries,
        efforts);
  }

  private static boolean[][] skills(
      final Properties kv, final String prefix, final int rows, final int nSkills) {
    final boolean[][] matrix = new boolean[rows][nSkills];
    for (int row = 0; row < rows; row++) {
      final int n = integer(kv, prefix + "." + row + ".skill.number");
      for (int k = 0; k < n; k++) {
        matrix[row][integer(kv, prefix + "." + row + ".skill." + k)] = true;
      }
    }
    return matrix;
  }

  private static String string(final Properties kv, final String key) {
    final String value = kv.getProperty(key);
    if (value == null) {
      throw new IllegalArgumentException("benchmark instance file without " + key);
    }
    return value.trim();
  }

  private static int integer(final Properties kv, final String key) {
    return Integer.parseInt(string(kv, key));
  }

  private static List<String> namesIn(final Path directory) {
    try (Stream<Path> files = Files.list(directory)) {
      return files
          .map(path -> path.getFileName().toString())
          .filter(name -> name.endsWith(SUFFIX))
          .map(Benchmarks::nameOf)
          .sorted()
          .toList();
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Benchmarks() {}
}
