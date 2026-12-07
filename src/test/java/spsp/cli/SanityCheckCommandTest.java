package spsp.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import spsp.App;

/** {@code spsp sanity-check} as the user runs it, on a short run. */
class SanityCheckCommandTest {

  @TempDir Path figures;

  private static int launch(final ByteArrayOutputStream err, final String... args) {
    return App.run(
        args,
        new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
        new PrintStream(err, true, StandardCharsets.UTF_8));
  }

  private static List<String> lines(final Path file) throws IOException {
    return Files.readAllLines(file);
  }

  @Test
  void aShortRunWritesTheSurfaceAndTheBestFrontOfEachInstance() throws IOException {
    final ByteArrayOutputStream err = new ByteArrayOutputStream();
    final int code =
        launch(
            err,
            "sanity-check",
            "--benchmark", "inst10-5-10-5",
            "--benchmark", "inst10-5-5",
            "--runs", "2",
            "--evals", "2000",
            "--jobs", "2",
            "--figures", figures.toString());
    assertEquals(0, code, err.toString(StandardCharsets.UTF_8));

    for (final String name : List.of("inst10-5-10-5", "inst10-5-5")) {
      final List<String> best = lines(figures.resolve("sanity-" + name + "-best.csv"));
      final List<String> surface = lines(figures.resolve("sanity-" + name + "-attainment.csv"));
      assertEquals("cost,duration", best.get(0));
      assertTrue(best.size() > 1, name + ": a feasible front in 2 runs of 2,000 evaluations");
      // with 2 runs the 50% surface needs ceil(0.5 x 2) = 1 run: the best front of both runs
      assertEquals(best, surface, name);
      double lastCost = Double.NEGATIVE_INFINITY;
      double lastDuration = Double.POSITIVE_INFINITY;
      for (final String row : best.subList(1, best.size())) {
        final String[] cells = row.split(",");
        final double cost = Double.parseDouble(cells[0]);
        final double duration = Double.parseDouble(cells[1]);
        assertTrue(cost > lastCost && duration < lastDuration, name + ": non-dominated " + row);
        lastCost = cost;
        lastDuration = duration;
      }
      final String picture = Files.readString(figures.resolve("sanity-" + name + ".tex"));
      assertTrue(picture.contains("sanity-" + name + "-best.csv"), picture);
      assertTrue(picture.contains("sanity-" + name + "-attainment.csv"), picture);
    }
    final String document = Files.readString(figures.resolve("sanity-check.tex"));
    assertTrue(document.contains("\\input{sanity-inst10-5-10-5.tex}"), document);
    assertTrue(document.contains("\\input{sanity-inst10-5-5.tex}"), document);
    // inst10-5-5 is i10-5g5, drawn in Chicano et al. (2011), Fig. 3
    assertTrue(
        Files.readString(figures.resolve("sanity-inst10-5-5.tex")).contains("Fig.~3"),
        "names the paper's figure");
  }

  @Test
  void anUnknownInstanceFailsNamingIt() {
    final ByteArrayOutputStream err = new ByteArrayOutputStream();
    final int code =
        launch(
            err, "sanity-check", "--benchmark", "inst99-1-1", "--figures", figures.toString());
    assertEquals(App.EXIT_FAILED, code);
    assertTrue(err.toString(StandardCharsets.UTF_8).contains("inst99-1-1"));
  }
}
