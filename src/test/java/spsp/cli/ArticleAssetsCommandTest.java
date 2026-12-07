package spsp.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import spsp.App;

/** {@code spsp article-assets} as the user runs it. */
class ArticleAssetsCommandTest {

  @TempDir Path out;

  private static Path study() throws URISyntaxException {
    return Path.of(ArticleAssetsCommandTest.class.getResource("/article-assets/README.md").toURI())
        .resolveSibling("study");
  }

  private static int launch(final ByteArrayOutputStream err, final String... args) {
    return App.run(
        args,
        new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
        new PrintStream(err, true, StandardCharsets.UTF_8));
  }

  @Test
  void writesTheTablesAndTheFiguresFilesIntoOut() throws URISyntaxException {
    final ByteArrayOutputStream err = new ByteArrayOutputStream();
    final int code =
        launch(err, "article-assets", "--results", study().toString(), "--out", out.toString());
    assertEquals(0, code, err.toString(StandardCharsets.UTF_8));
    for (final String file :
        List.of(
            "concorrentes.tex", "gap.tex", "preco.tex", "oraculo.tex", "curva.tex",
            "curva-constante.csv", "curva-pontos.csv")) {
      assertTrue(Files.isRegularFile(out.resolve(file)), file);
    }
  }

  @Test
  void aMissingCsvFailsSayingWhichAndHowToWriteIt() {
    final ByteArrayOutputStream err = new ByteArrayOutputStream();
    final int code =
        launch(err, "article-assets", "--results", out.toString(), "--out", out.toString());
    assertEquals(App.EXIT_FAILED, code);
    final String message = err.toString(StandardCharsets.UTF_8);
    assertTrue(message.contains("study-competitors.csv"), message);
    assertTrue(message.contains("analyse"), message);
  }
}
