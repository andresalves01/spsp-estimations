package spsp.study;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import spsp.planning.ApproachNames;

/**
 * The grid of (benchmark instance, run, approach): resumable and run in parallel. NSGA-II is
 * stochastic, so these tests check which records exist and what they hold, not the fronts.
 */
class GridTest {

  private static final String SMALL = "inst10-5-10-5"; // T = 10, E = 5
  private static final String REGRESSION = ApproachNames.REGRESSION;
  private static final PrintStream QUIET =
      new PrintStream(PrintStream.nullOutputStream(), true, StandardCharsets.UTF_8);

  @Test
  void byDefaultEveryApproachButTheOracleRuns() {
    assertEquals(
        List.of(
            ApproachNames.CONSTANT,
            ApproachNames.ANALOGY,
            ApproachNames.REGRESSION,
            ApproachNames.PROBABILISTIC),
        Grid.defaultApproaches());
  }

  @Test
  void aSmokeGridWritesOneRecordPerRunAndApproachAndARestartDoesNoWork(
      @TempDir final Path results) {
    final RecordsStore store = new RecordsStore(results);
    final List<String> approaches = Grid.defaultApproaches();
    final Grid grid = new Grid(List.of(SMALL), List.of(0, 1), approaches, 2000, results, 2);

    final Grid.Summary first = grid.run(QUIET);

    for (final int run : List.of(0, 1)) {
      assertFalse(Files.exists(store.recordPath(SMALL, run, ApproachNames.ORACLE)));
      for (final String approach : approaches) {
        final RunRecord record = store.read(store.recordPath(SMALL, run, approach));
        assertEquals(SMALL, record.benchmark());
        assertEquals(run, record.run());
        assertEquals(approach, record.approach());
        assertEquals(RunRecord.OK, record.status());
        assertEquals(Seeds.runSeed(SMALL, run), record.seeds().run());
        assertTrue(record.instance().sourceProject() != null);
        assertEquals(2000, record.nEvals().requested());
        assertTrue(record.timing().totalS() > 0);
        assertFalse(record.codeVersion().isBlank());
      }
    }
    assertEquals(new Grid.Summary(2 * approaches.size(), 0, 0), first);
    final Map<Path, String> stored = snapshot(results);

    final Grid.Summary second = grid.run(QUIET);

    assertEquals(new Grid.Summary(0, 2 * approaches.size(), 0), second);
    assertEquals(stored, snapshot(results));
  }

  @Test
  void everyApproachOfARunRecordsTheSameSourceProjectBoundIssuesAndSalaries(
      @TempDir final Path results) {
    final RecordsStore store = new RecordsStore(results);
    final List<String> approaches = Grid.defaultApproaches();

    new Grid(List.of(SMALL), List.of(0, 1), approaches, 300, results, 1).run(QUIET);

    for (final int run : List.of(0, 1)) {
      final List<RunRecord> records =
          approaches.stream().map(a -> store.read(store.recordPath(SMALL, run, a))).toList();
      final RunRecord first = records.get(0);
      for (final RunRecord record : records) {
        assertEquals(first.instance().sourceProject(), record.instance().sourceProject());
        assertEquals(first.instance().issues(), record.instance().issues());
        assertArrayEquals(first.instance().salaries(), record.instance().salaries());
        assertArrayEquals(first.instance().experience(), record.instance().experience());
        assertEquals(first.seeds().run(), record.seeds().run());
      }
      assertEquals(
          records.size(),
          records.stream().map(r -> r.seeds().approach()).collect(Collectors.toSet()).size());
    }
  }

  @Test
  void theOracleRunsOnlyWhenNamed(@TempDir final Path results) {
    final RecordsStore store = new RecordsStore(results);

    new Grid(List.of(SMALL), List.of(0), List.of(ApproachNames.ORACLE), 300, results, 1)
        .run(QUIET);

    final RunRecord oracle = store.read(store.recordPath(SMALL, 0, ApproachNames.ORACLE));
    assertEquals(RunRecord.OK, oracle.status());
    assertEquals(List.of("oracle.json"), files(store.runDir(SMALL, 0)));
  }

  @Test
  void failedRunsAreRecordedWithTheirReasonAndTheGridGoesOn(@TempDir final Path folder)
      throws IOException {
    final String infeasible =
        RunnerTest.writeInfeasibleBenchmark(folder.resolve("infeasible-2-2.conf")).toString();
    final String broken =
        RunnerTest.writeBrokenBenchmark(folder.resolve("broken-1-1.conf")).toString();
    final Path results = folder.resolve("results");
    final RecordsStore store = new RecordsStore(results);

    final Grid.Summary summary =
        new Grid(List.of(infeasible, broken, SMALL), List.of(0), List.of(REGRESSION), 1500,
                results, 2)
            .run(QUIET);

    assertEquals(new Grid.Summary(3, 0, 2), summary);
    assertEquals(RunRecord.OK, store.read(store.recordPath(SMALL, 0, REGRESSION)).status());
    final RunRecord noPlan = store.read(store.recordPath("infeasible-2-2", 0, REGRESSION));
    assertEquals(RunRecord.FAILED, noPlan.status());
    assertEquals(RunRecord.NO_FEASIBLE_PLAN, noPlan.reason());
    final RunRecord crashed = store.read(store.recordPath("broken-1-1", 0, REGRESSION));
    assertEquals(RunRecord.FAILED, crashed.status());
    assertTrue(crashed.reason().contains("NumberFormatException"), crashed.reason());
    assertTrue(crashed.error().traceback().contains("NumberFormatException"));
    assertTrue(crashed.error().traceback().contains("Benchmarks.read"));
    assertEquals(0, crashed.front().size());
    for (final RunRecord record : List.of(noPlan, crashed)) {
      assertEquals(0, record.run());
      assertEquals(REGRESSION, record.approach());
      assertEquals(1500, record.nEvals().requested());
      assertTrue(record.timing().totalS() > 0);
      assertFalse(record.codeVersion().isBlank());
    }
  }

  @Test
  void aRestartRetriesRunsThatRaisedAndKeepsEveryOtherRecord(@TempDir final Path folder)
      throws IOException {
    final String infeasible =
        RunnerTest.writeInfeasibleBenchmark(folder.resolve("infeasible-2-2.conf")).toString();
    final String broken =
        RunnerTest.writeBrokenBenchmark(folder.resolve("broken-1-1.conf")).toString();
    final Path results = folder.resolve("results");
    final RecordsStore store = new RecordsStore(results);
    final Grid grid =
        new Grid(
            List.of(infeasible, broken, SMALL), List.of(0), List.of(REGRESSION), 1500, results, 1);
    grid.run(QUIET);
    final Map<String, String> kept = new TreeMap<>();
    for (final String name : List.of("infeasible-2-2", SMALL)) {
      kept.put(name, read(store.recordPath(name, 0, REGRESSION)));
    }

    final Grid.Summary again = grid.run(QUIET);

    assertEquals(new Grid.Summary(1, 2, 1), again);
    for (final String name : kept.keySet()) {
      assertEquals(kept.get(name), read(store.recordPath(name, 0, REGRESSION)));
    }
  }

  @Test
  void theGridPrintsProgressAndAnEstimateOfTheTimeLeft(@TempDir final Path results) {
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

    new Grid(List.of(SMALL), List.of(0, 1), List.of(REGRESSION), 300, results, 1)
        .run(new PrintStream(bytes, true, StandardCharsets.UTF_8));

    final List<String> progress =
        bytes.toString(StandardCharsets.UTF_8).lines().filter(l -> l.startsWith("[")).toList();
    assertEquals(2, progress.size());
    assertTrue(progress.get(0).startsWith("[1/2]"), progress.get(0));
    assertTrue(progress.get(1).startsWith("[2/2]"), progress.get(1));
    assertTrue(progress.stream().allMatch(l -> l.contains("elapsed") && l.contains("left")));
    assertTrue(
        progress.stream().anyMatch(l -> l.contains(SMALL + " run 01 regression: ok")),
        progress.toString());
  }

  @Test
  void aGridRefusesToMixWithRecordsOfAnotherNumberOfEvaluations(@TempDir final Path results) {
    new Grid(List.of(SMALL), List.of(0), List.of(REGRESSION), 300, results, 1).run(QUIET);
    final Map<Path, String> stored = snapshot(results);

    final IllegalArgumentException refused =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                new Grid(List.of(SMALL), List.of(0), List.of(REGRESSION), 400, results, 1)
                    .run(QUIET));

    assertTrue(refused.getMessage().contains("evaluations"), refused.getMessage());
    assertEquals(stored, snapshot(results));
  }

  @Test
  void aGridRefusesAResultsFolderHoldingRecordsOfAnotherSchema(@TempDir final Path results)
      throws IOException {
    // a Python (schema 1) record in a run folder the grid would write to: its instance and
    // approach names are not this version's, so the two must not be judged together
    final Path python = new RecordsStore(results).runDir(SMALL, 3).resolve("oracle.json");
    Files.createDirectories(python.getParent());
    try (var in = GridTest.class.getResourceAsStream("/python-records/oracle.json")) {
      Files.write(python, in.readAllBytes());
    }
    final Map<Path, String> stored = snapshot(results);

    final IllegalArgumentException refused =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                new Grid(List.of(SMALL), List.of(3), List.of(REGRESSION), 300, results, 1)
                    .run(QUIET));

    assertTrue(refused.getMessage().contains(python.toString()), refused.getMessage());
    assertTrue(refused.getMessage().contains("schema 1"), refused.getMessage());
    assertEquals(stored, snapshot(results));
  }

  @Test
  void anUnknownApproachOrBenchmarkInstanceIsRefusedBeforeAnythingRuns(
      @TempDir final Path results) {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new Grid(List.of(SMALL), List.of(0), List.of("guided-guess"), 300, results, 1)
                .run(QUIET));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new Grid(List.of("inst99-1-1-1"), List.of(0), List.of(REGRESSION), 300, results, 1)
                .run(QUIET));
    assertFalse(Files.exists(results.resolve(SMALL)));
  }

  private static Map<Path, String> snapshot(final Path folder) {
    try (Stream<Path> paths = Files.walk(folder)) {
      return paths
          .filter(Files::isRegularFile)
          .collect(
              Collectors.toMap(folder::relativize, GridTest::read, (a, b) -> a, TreeMap::new));
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String read(final Path path) {
    try {
      return Files.readString(path);
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<String> files(final Path folder) {
    return Arrays.stream(folder.toFile().list()).sorted().toList();
  }
}
