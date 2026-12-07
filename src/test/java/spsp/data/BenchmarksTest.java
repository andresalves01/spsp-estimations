package spsp.data;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class BenchmarksTest {

  private static int[] trueAt(final boolean[] row) {
    return IntStream.range(0, row.length).filter(i -> row[i]).toArray();
  }

  @Test
  void parsesAMalagaFile() {
    final Benchmark benchmark = Benchmarks.load("inst10-5-10-5");
    assertEquals("inst10-5-10-5", benchmark.name());
    assertEquals(10, benchmark.nTasks());
    assertEquals(5, benchmark.nEmployees());
    assertEquals(10, benchmark.nSkills());
    assertArrayEquals(new int[] {0, 3, 4}, benchmark.predecessors()[5]);
    assertArrayEquals(new int[] {5, 8}, trueAt(benchmark.requiredSkills()[5]));
    assertArrayEquals(new int[] {0, 1, 3, 8}, trueAt(benchmark.employeeSkills()[0]));
    assertEquals(11192.525222442773, benchmark.salaries()[0]);
    assertEquals(10448.133483293168, benchmark.salaries()[4]);
    assertEquals(7.0, benchmark.efforts()[4]);
  }

  @Test
  void listsAndLoadsTheEighteenGroupTwoInstances() {
    final List<String> names = Benchmarks.names();
    assertEquals(18, names.size());
    assertEquals("inst10-10-10-5", names.get(0));
    for (final String name : names) {
      final Benchmark benchmark = Benchmarks.load(name);
      // inst{T}-{E}-10-{M}: T tasks, E employees, 10 skills
      final String[] parts = name.substring("inst".length()).split("-");
      assertEquals(Integer.parseInt(parts[0]), benchmark.nTasks(), name);
      assertEquals(Integer.parseInt(parts[1]), benchmark.nEmployees(), name);
      assertEquals(10, benchmark.nSkills(), name);
    }
  }

  @Test
  void loadsTheFourOriginalGroupOneInstances() {
    final List<String> names = Benchmarks.originalNames();
    assertEquals(List.of("inst10-5-5", "inst20-15-10", "inst30-15-5", "inst30-5-5"), names);
    for (final String name : names) {
      final Benchmark benchmark = Benchmarks.loadOriginal(name);
      // inst{T}-{E}-{S}: T tasks, E employees, S skills
      final String[] parts = name.substring("inst".length()).split("-");
      assertEquals(Integer.parseInt(parts[0]), benchmark.nTasks(), name);
      assertEquals(Integer.parseInt(parts[1]), benchmark.nEmployees(), name);
      assertEquals(Integer.parseInt(parts[2]), benchmark.nSkills(), name);
      assertTrue(Arrays.stream(benchmark.efforts()).allMatch(effort -> effort > 0), name);
    }
  }

  @Test
  void loadsAConfFileByItsPath() {
    final Benchmark benchmark =
        Benchmarks.load(Path.of("data/instances/chicano-2011-figures/inst10-5-5.conf").toString());
    assertEquals("inst10-5-5", benchmark.name());
    // graph.arc.number=20 in the file
    assertEquals(20, Arrays.stream(benchmark.predecessors()).mapToInt(p -> p.length).sum());
  }

  @Test
  void refusesAnUnknownInstance() {
    assertThrows(IllegalArgumentException.class, () -> Benchmarks.load("inst99-1-1-1"));
  }
}
