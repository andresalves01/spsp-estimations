package spsp.analysis.article;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import spsp.study.StudySummary;

/**
 * The article's figure: each competitor's met share against its promised duration, over the
 * constant's exact curve. Written as two CSVs of points and a pgfplots picture that draws them,
 * so the figure takes the article's fonts and needs no plotting library.
 *
 * <p>Shape for the base, colour for the rung, the uncalibrated regression on top in its own mark,
 * the legend in two columns at the lower right.
 */
final class CurveFigure {

  static final String CURVE_FILE = "curva-constante.csv";
  static final String POINTS_FILE = "curva-pontos.csv";

  /** The curve is kept from this share of the smallest promise to that of the largest. */
  private static final double BELOW = 0.9;

  private static final double ABOVE = 1.05;

  private static final String X = "promised_duration_median";
  private static final String Y = "met";

  /** The rungs' colours, lightest for the mean. */
  private static final Map<String, String> RUNG_COLOURS =
      Map.of("mean", "86B6EF", "p75", "3987E5", "p80", "1C5CAB", "p90", "0D366B");

  /** The bases' marks. */
  private static final Map<String, String> BASE_MARKS =
      Map.of("constant", "*", "analogy", "square*", "regression", "triangle*");

  /** The constant's curve where the competitors promise, as {@code factor,x,y}. */
  static String curve(final Csv curve, final Csv competitors) {
    double smallest = Double.POSITIVE_INFINITY;
    double largest = Double.NEGATIVE_INFINITY;
    for (final Csv.Row row : competitors.rows()) {
      final double promised = row.number(X);
      if (!Double.isNaN(promised) && Portuguese.inArticle(row.text("competitor"))) {
        smallest = Math.min(smallest, promised);
        largest = Math.max(largest, promised);
      }
    }
    final StringBuilder csv = new StringBuilder("factor," + X + "," + Y + "\n");
    for (final Csv.Row row : curve.rows()) {
      final double promised = row.number(X);
      if (promised >= BELOW * smallest && promised <= ABOVE * largest) {
        csv.append(String.join(",", row.text("factor"), row.text(X), row.text(Y))).append('\n');
      }
    }
    return csv.toString();
  }

  /** The competitors' points, ladder first and extras after, so the extras are drawn on top. */
  static String points(final Csv competitors) {
    final List<Csv.Row> ladder = new ArrayList<>();
    final List<Csv.Row> extras = new ArrayList<>();
    for (final Csv.Row row : competitors.rows()) {
      if (Double.isNaN(row.number(X))
          || Double.isNaN(row.number(Y))
          || !Portuguese.inArticle(row.text("competitor"))) {
        continue;
      }
      (Portuguese.EXTRAS.containsKey(row.text("competitor")) ? extras : ladder).add(row);
    }
    final StringBuilder csv = new StringBuilder("competitor," + X + "," + Y + "\n");
    for (final Csv.Row row : concat(ladder, extras)) {
      csv.append(String.join(",", row.text("competitor"), row.text(X), row.text(Y)))
          .append('\n');
    }
    return csv.toString();
  }

  /** The pgfplots picture, reading both CSVs from {@code \curvadir} (default {@code generated}). */
  static String picture() {
    final List<String> classes = new ArrayList<>();
    for (final String base : Portuguese.BASES.keySet()) {
      for (final String rung : Portuguese.RUNGS.keySet()) {
        classes.add(
            "    %s-%s={mark=%s, mark size=3pt, draw=curvacontorno, fill=curva%s},"
                .formatted(base, rung, BASE_MARKS.get(base), rung));
      }
    }
    final String uncalibrated = StudySummary.EXTRAS.get(0);
    classes.add(
        "    %s={mark=triangle*, mark size=3pt, draw=white, fill=curvasemcalibrar}"
            .formatted(uncalibrated));

    final List<String> legend = new ArrayList<>();
    legend.add(legend("color=curvalinha, line width=1pt", "Constante, qualquer fator"));
    for (final Map.Entry<String, String> base : Portuguese.BASES.entrySet()) {
      legend.add(
          legend(
              "only marks, mark=" + BASE_MARKS.get(base.getKey()) + ", color=curvalinha",
              base.getValue()));
    }
    for (final Map.Entry<String, String> rung : Portuguese.RUNGS.entrySet()) {
      legend.add(
          legend("only marks, mark=square*, color=curva" + rung.getKey(), capitalise(rung)));
    }
    legend.add(
        legend(
            "only marks, mark=triangle*, color=curvasemcalibrar",
            Portuguese.EXTRAS.get(uncalibrated)));

    final StringBuilder colours = new StringBuilder();
    for (final String rung : Portuguese.RUNGS.keySet()) {
      colours.append(
          "\\definecolor{curva%s}{HTML}{%s}\n".formatted(rung, RUNG_COLOURS.get(rung)));
    }
    return """
        %% The article's figure, written by `spsp article-assets` with the two CSVs it reads.
        %% Needs \\usepackage{pgfplots}; \\curvadir is the folder of the CSVs, from the article's.
        \\providecommand{\\curvadir}{generated}
        \\definecolor{curvalinha}{HTML}{6F6E69}
        \\definecolor{curvagrade}{HTML}{E4E3DF}
        \\definecolor{curvacontorno}{HTML}{1F1F1C}
        \\definecolor{curvasemcalibrar}{HTML}{BDBCB6}
        %s\
        \\begin{tikzpicture}
        \\begin{axis}[
          width=0.9\\textwidth, height=0.53\\textwidth,
          xlabel={Duração prometida (mediana, $\\times$ menor duração realizada)},
          ylabel={Fração de promessas cumpridas},
          ymin=-0.02, ymax=1.03, enlarge x limits=0.05,
          axis lines*=left,
          grid=major, grid style={draw=curvagrade, line width=0.6pt},
          label style={font=\\footnotesize}, tick label style={font=\\footnotesize},
          /pgf/number format/use comma,
          legend pos=south east, transpose legend, legend columns=5, legend cell align=left,
          legend style={draw=none, fill=none, font=\\scriptsize},
          table/col sep=comma,
        ]
        \\addplot[forget plot, no marks, color=curvalinha, line width=1pt]
          table[x=%s, y=%s]{\\curvadir/%s};
        \\addplot[forget plot, scatter, only marks, line width=0.6pt,
          scatter src=explicit symbolic, scatter/classes={
        %s
          }]
          table[x=%s, y=%s, meta=competitor]{\\curvadir/%s};
        %s
        \\end{axis}
        \\end{tikzpicture}
        """
        .formatted(
            colours,
            X,
            Y,
            CURVE_FILE,
            String.join("\n", classes),
            X,
            Y,
            POINTS_FILE,
            String.join("\n", legend));
  }

  private static String legend(final String image, final String entry) {
    return "\\addlegendimage{" + image + "}\n\\addlegendentry{" + entry + "}";
  }

  /** The rung's label with only its first letter upper case: "Média" for the mean. */
  private static String capitalise(final Map.Entry<String, String> rung) {
    final String label = rung.getValue();
    return label.substring(0, 1).toUpperCase(Locale.ROOT)
        + label.substring(1).toLowerCase(Locale.ROOT);
  }

  private static List<Csv.Row> concat(final List<Csv.Row> first, final List<Csv.Row> second) {
    final List<Csv.Row> all = new ArrayList<>(first);
    all.addAll(second);
    return all;
  }

  private CurveFigure() {}
}
