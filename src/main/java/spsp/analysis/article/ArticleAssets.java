package spsp.analysis.article;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The article's tables and figures in Portuguese, built only from the CSVs that {@code analyse}
 * writes, so every number in the article comes from the stored results.
 */
public final class ArticleAssets {

  /**
   * Reads {@code results}' {@code study-*.csv} and writes the assets into {@code out}, created if
   * missing. Returns the files written.
   */
  public static List<Path> write(final Path results, final Path out) throws IOException {
    Files.createDirectories(out);
    final List<Path> written = new ArrayList<>();
    final Csv competitors = Csv.read(results.resolve("study-competitors.csv"));
    final Csv gaps = Csv.read(results.resolve("study-gap.csv"));
    final Csv gapSummary = Csv.read(results.resolve("study-gap-summary.csv"));
    final Csv gapTests = Csv.read(results.resolve("study-gap-tests.csv"));
    written.add(write(out.resolve("concorrentes.tex"), Tables.competitors(competitors)));
    written.add(write(out.resolve("gap.tex"), Tables.gap(gaps, gapSummary, gapTests)));
    final Csv curve = Csv.read(results.resolve("study-constant-curve.csv"));
    written.add(write(out.resolve("preco.tex"), Tables.price(curve)));
    final Csv regret = Csv.read(results.resolve("study-regret.csv"));
    written.add(write(out.resolve("oraculo.tex"), Tables.regret(regret)));
    written.add(
        write(out.resolve(CurveFigure.CURVE_FILE), CurveFigure.curve(curve, competitors)));
    written.add(write(out.resolve(CurveFigure.POINTS_FILE), CurveFigure.points(competitors)));
    written.add(write(out.resolve("curva.tex"), CurveFigure.picture()));
    final Csv fronts = Csv.read(results.resolve("study-typical-run.csv"));
    for (final Map.Entry<String, String> series : FrontsFigure.FILES.entrySet()) {
      written.add(
          write(out.resolve(series.getValue()), FrontsFigure.points(fronts, series.getKey())));
    }
    written.add(write(out.resolve("fronteira.tex"), FrontsFigure.picture(fronts)));
    return written;
  }

  private static Path write(final Path file, final String text) throws IOException {
    Files.writeString(file, text, StandardCharsets.UTF_8);
    return file;
  }

  private ArticleAssets() {}
}
