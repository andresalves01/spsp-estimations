package spsp.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The options of a command line, as the later commands read them. */
class ArgumentsTest {

  private static final List<Option> DECLARED =
      List.of(
          new Option("runs", "RUN...", "runs"),
          new Option("benchmark", "NAME", "repeatable"),
          new Option("evals", "N", "evaluations"),
          new Option("results", "DIR", "results"));

  private static Arguments parse(final String... tokens) throws UsageException {
    return Arguments.parse(DECLARED, List.of(tokens));
  }

  @Test
  void anOptionWithSeveralValuesTakesEveryTokenUpToTheNextOption() throws UsageException {
    final Arguments arguments = parse("--runs", "0-3", "7", "--evals", "2000");
    assertEquals(List.of("0-3", "7"), arguments.strings("runs"));
    assertEquals(Optional.of(2000), arguments.integer("evals"));
  }

  @Test
  void aRepeatedOptionAppendsItsValues() throws UsageException {
    final Arguments arguments = parse("--benchmark", "a", "--benchmark", "b");
    assertEquals(List.of("a", "b"), arguments.strings("benchmark"));
  }

  @Test
  void anAbsentOptionIsEmptyAndTheCommandPicksTheDefault() throws UsageException {
    final Arguments arguments = parse("--results", "/tmp/r");
    assertFalse(arguments.has("evals"));
    assertEquals(Optional.empty(), arguments.integer("evals"));
    assertEquals(List.of(), arguments.strings("runs"));
    assertEquals(Optional.of(Path.of("/tmp/r")), arguments.path("results"));
  }

  @Test
  void malformedCommandLinesAreRefused() {
    assertThrows(UsageException.class, () -> parse("--evals"));
    assertThrows(UsageException.class, () -> parse("--evals", "1", "2"));
    assertThrows(UsageException.class, () -> parse("stray"));
    assertThrows(UsageException.class, () -> parse("--jobs", "3"));
    assertThrows(UsageException.class, () -> parse("--evals", "many").integer("evals"));
  }
}
