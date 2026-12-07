package spsp.sanity;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The sanity check's figures, as CSV data drawn by pgfplots (no plotting library): per instance,
 * the 50% attainment surface and the best front over all runs as {@code cost,duration} CSVs and a
 * tikzpicture that draws them as staircases, with the cost floor of continuous dedications as a
 * dotted line; and one document, {@code sanity-check.tex}, with one page per instance.
 *
 * <p>Where Chicano et al. (2011) have a figure for the instance, the axes span the paper's tick
 * range plus R's default 4% margin, widened only if the best front falls outside it.
 */
public final class SanityFigures {

  /** The document that draws every instance of a run, one page each. */
  public static final String DOCUMENT = "sanity-check.tex";

  /** R's default axis margin, for the paper's axes. */
  private static final double PAPER_MARGIN = 0.04;

  /** The axis margin for the instances the paper does not draw. */
  private static final double MARGIN = 0.05;

  /** At most this many intervals between the cost ticks. */
  private static final int MAX_TICKS = 8;

  /** Headroom above the longest duration for the legend, where the paper has no figure. */
  private static final double HEADROOM = 1.3;

  private static final String COLOURS =
      """
      \\definecolor{sanityink}{HTML}{222222}
      \\definecolor{sanitymuted}{HTML}{8A8A85}
      \\definecolor{sanitybest}{HTML}{2A78D6}
      \\definecolor{sanitymedian}{HTML}{EB6834}
      \\definecolor{sanitygrid}{HTML}{E6E5E0}
      """;

  /** The two CSVs of an instance's result. */
  public static String bestFile(final String benchmark) {
    return "sanity-" + benchmark + "-best.csv";
  }

  public static String attainmentFile(final String benchmark) {
    return "sanity-" + benchmark + "-attainment.csv";
  }

  /** The tikzpicture of an instance. */
  public static String pictureFile(final String benchmark) {
    return "sanity-" + benchmark + ".tex";
  }

  /**
   * Writes the CSVs and the picture of every result, and the document that draws them, into
   * {@code directory}; returns the files written.
   */
  public static List<Path> write(final List<SanityResult> results, final Path directory)
      throws IOException {
    Files.createDirectories(directory);
    final List<Path> written = new ArrayList<>();
    final StringBuilder pages = new StringBuilder();
    for (final SanityResult result : results) {
      final String name = result.benchmark().name();
      written.add(write(directory.resolve(bestFile(name)), csv(result.bestFront())));
      written.add(write(directory.resolve(attainmentFile(name)), csv(result.attainment())));
      written.add(write(directory.resolve(pictureFile(name)), picture(result)));
      pages.append("\\input{").append(pictureFile(name)).append("}\n");
    }
    written.add(write(directory.resolve(DOCUMENT), document(pages.toString())));
    return written;
  }

  private static Path write(final Path file, final String content) throws IOException {
    Files.writeString(file, content);
    return file;
  }

  static String csv(final double[][] points) {
    final StringBuilder csv = new StringBuilder("cost,duration\n");
    for (final double[] point : points) {
      csv.append(number(point[0])).append(',').append(number(point[1])).append('\n');
    }
    return csv.toString();
  }

  /** The shortest decimal that reads back as the same double, with no exponent for pgfplots. */
  private static String number(final double value) {
    return new BigDecimal(Double.toString(value)).stripTrailingZeros().toPlainString();
  }

  private static String document(final String pages) {
    return """
        %% The sanity check against Chicano et al. (2011), written by `spsp sanity-check`.
        %% One page per instance; compile with pdflatex in this folder.
        \\documentclass[tikz]{standalone}
        \\usepackage{pgfplots}
        \\pgfplotsset{compat=1.18}
        \\begin{document}
        %s\\end{document}
        """
        .formatted(pages);
  }

  static String picture(final SanityResult result) {
    final String name = result.benchmark().name();
    final Optional<PaperFigure> figure = PaperFigure.of(name);
    final double[][] best = result.bestFront();
    final double[][] median = result.attainment();
    final double floor = result.continuousCostFloor();
    final double[] limits = limits(figure, best, floor);

    String title = result.paperName() + " (" + name + ")";
    String note =
        String.format(
            Locale.US, "%d runs $\\times$ %,d evaluations", result.fronts().size(),
            result.evaluations());
    if (result.failures() > 0) {
      note += ", " + result.failures() + " without a feasible plan";
    }
    if (figure.isPresent()) {
      title += ": compare with Chicano et al.\\ 2011, Fig.~" + figure.get().number();
      note += "; axes span the paper's tick range";
    }

    final StringBuilder plots = new StringBuilder();
    if (best.length > 0) {
      plots.append(
          plot("const plot, no marks, color=sanitybest, line width=1.2pt", bestFile(name)));
      plots.append("\\addlegendentry{best front over all runs}\n");
    }
    if (median.length > 0) {
      plots.append(
          plot(
              "const plot, no marks, color=sanitymedian, line width=1.2pt, dashed",
              attainmentFile(name)));
      plots.append("\\addlegendentry{NSGA-II 50\\%-attainment}\n");
    }
    plots.append(
        "\\addplot[no marks, color=sanitymuted, line width=0.8pt, dotted]\n"
            + "  coordinates {(%s,%s) (%s,%s)};\n"
                .formatted(number(floor), number(limits[2]), number(floor), number(limits[3])));
    plots.append("\\addlegendentry{cost floor, continuous dedications}\n");

    return """
        %% Sanity check of %s against Chicano et al. (2011), written by `spsp sanity-check`.
        %% Needs \\usepackage{pgfplots}; \\sanitydir is the folder of the CSVs (default: here).
        \\providecommand{\\sanitydir}{.}
        %s\\begin{tikzpicture}
        \\begin{axis}[
          width=12cm, height=8.25cm,
          title={%s}, title style={font=\\small, color=sanityink},
          xlabel={Cost}, ylabel={Duration (months)},
          xmin=%s, xmax=%s, ymin=%s, ymax=%s, xtick distance=%s,
          scaled x ticks=false,
          xticklabel style={/pgf/number format/fixed, /pgf/number format/1000 sep={}},
          yticklabel style={/pgf/number format/1000 sep={}},
          label style={font=\\small}, tick label style={font=\\footnotesize},
          axis lines*=left,
          grid=major, grid style={draw=sanitygrid, line width=0.6pt},
          legend pos=north east, legend cell align=left,
          legend style={draw=none, fill=none, font=\\scriptsize},
          table/col sep=comma,
        ]
        %s\\node[anchor=south west, font=\\tiny, text=sanitymuted]
          at (rel axis cs:0.01,0.01) {%s};
        \\end{axis}
        \\end{tikzpicture}
        """
        .formatted(
            name,
            COLOURS,
            title,
            number(limits[0]),
            number(limits[1]),
            number(limits[2]),
            number(limits[3]),
            number(tickDistance(limits[1] - limits[0])),
            plots,
            note);
  }

  private static String plot(final String style, final String file) {
    return "\\addplot[%s]\n  table[x=cost, y=duration]{\\sanitydir/%s};\n".formatted(style, file);
  }

  /**
   * A tick step of 1, 2, 2.5 or 5 times a power of ten giving at most {@value #MAX_TICKS}
   * intervals: pgfplots' own choice crowds seven-digit costs.
   */
  private static double tickDistance(final double range) {
    final double power = Math.pow(10, Math.floor(Math.log10(range / MAX_TICKS)));
    for (final double factor : new double[] {1, 2, 2.5, 5}) {
      if (range / (factor * power) <= MAX_TICKS) {
        return factor * power;
      }
    }
    return 10 * power;
  }

  /** xmin, xmax, ymin, ymax. */
  private static double[] limits(
      final Optional<PaperFigure> figure, final double[][] best, final double floor) {
    if (figure.isPresent()) {
      final PaperFigure paper = figure.get();
      double x0 = paper.costFrom();
      double x1 = paper.costTo();
      double y0 = paper.durationFrom();
      double y1 = paper.durationTo();
      for (final double[] point : best) {
        x0 = Math.min(x0, point[0]);
        x1 = Math.max(x1, point[0]);
        y0 = Math.min(y0, point[1]);
        y1 = Math.max(y1, point[1]);
      }
      final double padX = PAPER_MARGIN * (x1 - x0);
      final double padY = PAPER_MARGIN * (y1 - y0);
      return new double[] {x0 - padX, x1 + padX, y0 - padY, y1 + padY};
    }
    // autoscale over the fronts and the floor line, with room for the legend
    double x0 = floor;
    double x1 = floor;
    double y1 = 1;
    for (final double[] point : best) {
      x0 = Math.min(x0, point[0]);
      x1 = Math.max(x1, point[0]);
      y1 = Math.max(y1, HEADROOM * point[1]);
    }
    final double padX = x1 > x0 ? MARGIN * (x1 - x0) : MARGIN * Math.abs(x0);
    return new double[] {x0 - padX, x1 + padX, 0, y1};
  }

  private SanityFigures() {}
}
