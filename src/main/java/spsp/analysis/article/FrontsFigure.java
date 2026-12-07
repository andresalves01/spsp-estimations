package spsp.analysis.article;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The article's figure of one run's fronts (from {@code study-typical-run.csv}): the constant's
 * promises at the mean rung, the same plans realised with the observed durations, and the
 * oracle's front. Written as one CSV per series, cost in thousands, and a pgfplots picture that
 * draws them, so the figure takes the article's fonts and needs no plotting library.
 */
final class FrontsFigure {

  /** Each series' CSV, by its name in {@code study-typical-run.csv}. */
  static final Map<String, String> FILES =
      Map.of(
          "promised", "fronteira-prometida.csv",
          "realised", "fronteira-realizada.csv",
          "oracle", "fronteira-oraculo.csv");

  /** At most this many steps between cost ticks. */
  private static final int TICKS = 4;

  private FrontsFigure() {}

  /**
   * One series' points, sorted by cost then duration: cost in thousands to 3 decimals, duration
   * in business days to 4, each rounded from the exact binary value, half to even.
   */
  static String points(final Csv fronts, final String series) {
    final List<double[]> points = new ArrayList<>();
    for (final Csv.Row row : fronts.rows()) {
      if (row.text("series").equals(series)) {
        points.add(new double[] {row.number("cost"), row.number("duration")});
      }
    }
    points.sort(
        Comparator.<double[]>comparingDouble(point -> point[0])
            .thenComparingDouble(point -> point[1]));
    final StringBuilder csv = new StringBuilder("custo,duracao\n");
    for (final double[] point : points) {
      csv.append(decimal(point[0] / 1000, 3)).append(',').append(decimal(point[1], 4)).append('\n');
    }
    return csv.toString();
  }

  /**
   * The pgfplots picture, reading the CSVs from {@code \fronteiradir} (default {@code
   * generated}).
   */
  static String picture(final Csv fronts) {
    if (fronts.rows().isEmpty()) {
      throw new IllegalArgumentException(fronts.file() + " holds no run to draw");
    }
    final Csv.Row first = fronts.rows().get(0);
    double least = Double.POSITIVE_INFINITY;
    double most = Double.NEGATIVE_INFINITY;
    for (final Csv.Row row : fronts.rows()) {
      least = Math.min(least, row.number("cost") / 1000);
      most = Math.max(most, row.number("cost") / 1000);
    }
    return """
        %% One run's fronts (%s, run %s, source project %s), written by `spsp article-assets` from
        %% the three CSVs beside it. The run is the one in which the constant at the mean rung was
        %% most typical: its median realised / promised duration was the closest to the median of
        %% that value over the instance's runs.
        %% Needs \\usepackage{pgfplots}; \\fronteiradir is the CSVs' folder, from the article's.
        \\providecommand{\\fronteiradir}{generated}
        \\definecolor{fronteiragrade}{HTML}{E4E3DF}
        \\definecolor{fronteirapromessa}{HTML}{0D366B}
        \\definecolor{fronteirarealizada}{HTML}{3987E5}
        \\definecolor{fronteiraoraculo}{HTML}{E07B39}
        \\begin{tikzpicture}
        \\begin{axis}[
          width=0.85\\textwidth, height=0.45\\textwidth, xtick distance=%s,
          xlabel={Custo (milhares)}, ylabel={Duração (dias úteis)},
          axis lines*=left, grid=major, grid style={draw=fronteiragrade, line width=0.6pt},
          label style={font=\\footnotesize}, tick label style={font=\\footnotesize},
          /pgf/number format/use comma, /pgf/number format/1000 sep={.},
          legend pos=north east, legend cell align=left,
          legend style={draw=none, fill=none, font=\\scriptsize},
          table/col sep=comma,
        ]
        \\addplot[only marks, mark=o, mark size=1.6pt, color=fronteirapromessa]
          table[x=custo, y=duracao]{\\fronteiradir/%s};
        \\addlegendentry{Constante no nível da média: promessa}
        \\addplot[only marks, mark=*, mark size=1.4pt, color=fronteirarealizada]
          table[x=custo, y=duracao]{\\fronteiradir/%s};
        \\addlegendentry{Os mesmos planos, realizados}
        \\addplot[only marks, mark=triangle*, mark size=1.8pt, color=fronteiraoraculo]
          table[x=custo, y=duracao]{\\fronteiradir/%s};
        \\addlegendentry{Oráculo}
        \\end{axis}
        \\end{tikzpicture}
        """
        .formatted(
            first.text("benchmark"),
            first.text("run"),
            first.text("source_project"),
            tickDistance(most - least),
            FILES.get("promised"),
            FILES.get("realised"),
            FILES.get("oracle"));
  }

  /**
   * A round distance between cost ticks: the smallest 1, 2 or 5 times a power of ten that splits
   * {@code range} into at most {@link #TICKS} steps, so the axis has a few labels that are easy to
   * read instead of pgfplots' default, which crowds a narrow range.
   */
  static String tickDistance(final double range) {
    final double raw = Math.max(range, 1e-9) / TICKS;
    final double power = Math.pow(10, Math.floor(Math.log10(raw)));
    for (final int step : new int[] {1, 2, 5, 10}) {
      if (step * power >= raw) {
        return new BigDecimal(step * power).round(new MathContext(1)).toPlainString();
      }
    }
    throw new AssertionError(range);
  }

  private static String decimal(final double value, final int digits) {
    return new BigDecimal(value).setScale(digits, RoundingMode.HALF_EVEN).toPlainString();
  }
}
