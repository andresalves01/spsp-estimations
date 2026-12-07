package spsp.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import spsp.App;

/** The launcher as a user meets it: what it prints and the exit code it returns. */
class AppTest {

  private record Outcome(int exitCode, String out, String err) {}

  private static Outcome launch(final String... args) {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    final ByteArrayOutputStream err = new ByteArrayOutputStream();
    final int code =
        App.run(
            args,
            new PrintStream(out, true, StandardCharsets.UTF_8),
            new PrintStream(err, true, StandardCharsets.UTF_8));
    return new Outcome(
        code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
  }

  private static final List<String> SPEC_COMMANDS =
      List.of(
          "run-one", "run-grid", "summarise-study", "analyse", "sanity-check", "article-assets");

  @Test
  void helpListsEveryCommandOfTheSpec() {
    for (final String alias : List.of("help", "--help", "-h")) {
      final Outcome outcome = launch(alias);
      assertEquals(0, outcome.exitCode());
      for (final String command : SPEC_COMMANDS) {
        assertTrue(
            outcome.out().contains("\n  " + command), command + " missing:\n" + outcome.out());
      }
    }
  }

  @Test
  void noArgumentsPrintsTheHelp() {
    final Outcome outcome = launch();
    assertEquals(0, outcome.exitCode());
    assertTrue(outcome.out().contains("run-grid"));
  }

  @Test
  void helpListsEachCommandsOptions() {
    final String help = launch("help").out();
    for (final String option :
        List.of(
            "--benchmark",
            "--run",
            "--approach",
            "--benchmarks",
            "--runs",
            "--approaches",
            "--evals",
            "--jobs",
            "--results",
            "--out",
            "--figure-benchmark",
            "--figure-run",
            "--figures")) {
      assertTrue(help.contains(option + " "), option + " missing:\n" + help);
    }
  }

  @Test
  void anUnknownCommandIsAMisuse() {
    final Outcome outcome = launch("optimise");
    assertEquals(2, outcome.exitCode());
    assertTrue(outcome.err().contains("unknown command: optimise"), outcome.err());
  }

  @Test
  void anUnknownOptionIsAMisuse() {
    final Outcome outcome = launch("run-grid", "--seed", "3");
    assertEquals(2, outcome.exitCode());
    assertTrue(outcome.err().contains("--seed"), outcome.err());
  }
}
