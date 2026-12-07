package spsp.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import spsp.App;
import spsp.study.Grid;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;

/**
 * {@code spsp run-one} and {@code spsp run-grid} as the user runs them.
 */
class RunCommandsTest {

  private static final String SMALL = "inst10-5-10-5";

  private record Outcome(int exitCode, String out, String err) {}

  /** Runs the launcher, capturing what the command prints (commands print to System.out). */
  private static Outcome launch(final String... args) {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    final ByteArrayOutputStream err = new ByteArrayOutputStream();
    final PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
    final PrintStream systemOut = System.out;
    final int code;
    System.setOut(outStream);
    try {
      code = App.run(args, outStream, new PrintStream(err, true, StandardCharsets.UTF_8));
    } finally {
      System.setOut(systemOut);
    }
    return new Outcome(
        code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
  }

  @Test
  void runOneStoresTheRecordOfOneBenchmarkInstanceRunAndApproachAndPrintsItsPath(
      @TempDir final Path results) {
    final Outcome outcome =
        launch(
            "run-one", "--benchmark", SMALL, "--run", "1", "--approach", "regression",
            "--evals", "500", "--results", results.toString());

    assertEquals(0, outcome.exitCode(), outcome.err());
    final Path stored = results.resolve(SMALL).resolve("run-01").resolve("regression.json");
    final RunRecord record = new RecordsStore(results).read(stored);
    assertEquals("regression", record.approach());
    assertEquals(500, record.nEvals().requested());
    assertTrue(outcome.out().contains(stored.toString()), outcome.out());
    assertTrue(outcome.out().contains(SMALL + " run 1 regression: ok"), outcome.out());
  }

  @Test
  void runOneNeedsItsBenchmarkInstanceRunAndAKnownApproach(@TempDir final Path results) {
    final String folder = results.toString();
    assertEquals(
        App.EXIT_MISUSE,
        launch("run-one", "--run", "0", "--approach", "regression", "--results", folder)
            .exitCode());
    assertEquals(
        App.EXIT_MISUSE,
        launch("run-one", "--benchmark", SMALL, "--approach", "regression", "--results", folder)
            .exitCode());
    final Outcome unknown =
        launch("run-one", "--benchmark", SMALL, "--run", "0", "--approach", "guided-guess");
    assertEquals(App.EXIT_MISUSE, unknown.exitCode());
    assertTrue(unknown.err().contains("guided-guess"), unknown.err());
    final Outcome noSuchInstance =
        launch(
            "run-one", "--benchmark", "inst99-1-1-1", "--run", "0", "--approach", "regression",
            "--results", folder);
    assertEquals(App.EXIT_FAILED, noSuchInstance.exitCode());
    assertTrue(noSuchInstance.err().contains("inst99-1-1-1"), noSuchInstance.err());
    assertFalse(Files.exists(results.resolve(SMALL)));
  }

  @Test
  void runGridRunsASubsetOfTheGrid(@TempDir final Path results) {
    final Outcome outcome =
        launch(
            "run-grid", "--benchmarks", SMALL, "--runs", "0-1", "--approaches", "regression",
            "--evals", "300", "--jobs", "2", "--results", results.toString());

    assertEquals(0, outcome.exitCode(), outcome.err());
    final RecordsStore store = new RecordsStore(results);
    for (final int run : List.of(0, 1)) {
      assertTrue(Files.isRegularFile(store.recordPath(SMALL, run, "regression")));
    }
    assertTrue(outcome.out().contains("[2/2]"), outcome.out());
  }

  @Test
  void runGridRunsEveryApproachButTheOracleUnlessTheOracleIsNamed(@TempDir final Path results) {
    final String folder = results.toString();
    final RecordsStore store = new RecordsStore(results);

    final Outcome byDefault =
        launch(
            "run-grid", "--benchmarks", SMALL, "--runs", "0", "--evals", "300", "--jobs", "4",
            "--results", folder);

    assertEquals(0, byDefault.exitCode(), byDefault.err());
    for (final String approach : Grid.defaultApproaches()) {
      assertTrue(Files.isRegularFile(store.recordPath(SMALL, 0, approach)), approach);
    }
    assertFalse(Files.exists(store.recordPath(SMALL, 0, "oracle")));

    final Outcome named =
        launch(
            "run-grid", "--benchmarks", SMALL, "--runs", "0", "--approaches", "oracle",
            "--evals", "300", "--results", folder);

    assertEquals(0, named.exitCode(), named.err());
    assertTrue(Files.isRegularFile(store.recordPath(SMALL, 0, "oracle")));
  }

  @Test
  void runGridRefusesAnotherNumberOfEvaluationsAndUnknownApproaches(@TempDir final Path results) {
    final String folder = results.toString();
    launch(
        "run-grid", "--benchmarks", SMALL, "--runs", "0", "--approaches", "regression",
        "--evals", "300", "--results", folder);

    final Outcome mixed =
        launch(
            "run-grid", "--benchmarks", SMALL, "--runs", "0", "--approaches", "regression",
            "--evals", "400", "--results", folder);
    assertEquals(App.EXIT_FAILED, mixed.exitCode());
    assertTrue(mixed.err().contains("evaluations"), mixed.err());

    final Outcome unknown =
        launch(
            "run-grid", "--benchmarks", SMALL, "--approaches", "guided-guess", "--results",
            folder);
    assertEquals(App.EXIT_MISUSE, unknown.exitCode());
    assertTrue(unknown.err().contains("guided-guess"), unknown.err());
  }

  @Test
  void runGridRefusesAResultsFolderHoldingOldSchemaRecords(@TempDir final Path results)
      throws Exception {
    final Path oldRecord = new RecordsStore(results).runDir(SMALL, 3).resolve("oracle.json");
    Files.createDirectories(oldRecord.getParent());
    try (var in = RunCommandsTest.class.getResourceAsStream("/records/oracle.json")) {
      Files.write(oldRecord, in.readAllBytes());
    }

    final Outcome mixed =
        launch(
            "run-grid", "--benchmarks", SMALL, "--runs", "3", "--approaches", "regression",
            "--evals", "300", "--results", results.toString());

    assertEquals(App.EXIT_FAILED, mixed.exitCode());
    assertTrue(mixed.err().contains(oldRecord + ": schema 1"), mixed.err());
    assertFalse(Files.exists(new RecordsStore(results).recordPath(SMALL, 3, "regression")));
  }

  @Test
  void runsAreNumbersAndInclusiveRanges() throws UsageException {
    assertEquals(List.of(0, 1, 2, 3, 7), RunGridCommand.runs(List.of("0-3", "7")));
    assertEquals(List.of(0, 1, 2, 5), RunGridCommand.runs(List.of("5", "0-2", "1")));
    assertEquals(List.of(4), RunGridCommand.runs(List.of("4-4")));
    assertEquals(IntStream.range(0, 30).boxed().toList(), RunGridCommand.runs(List.of()));
    for (final String bad : List.of("x", "3-1", "-2", "1-2-3", "")) {
      assertThrows(UsageException.class, () -> RunGridCommand.runs(List.of(bad)), bad);
    }
  }

  @Test
  void aMalformedRunRangeIsAMisuse() {
    final Outcome outcome = launch("run-grid", "--runs", "0-3", "x7");
    assertEquals(App.EXIT_MISUSE, outcome.exitCode());
    assertTrue(outcome.err().contains("x7"), outcome.err());
  }
}
