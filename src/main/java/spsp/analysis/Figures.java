package spsp.analysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;
import spsp.study.StudyJudging;
import spsp.study.StudySummary;

/**
 * The study's two figures, each as CSV data plus a pgfplots {@code .tex} (a {@code figure} that
 * reads those CSVs from the folder LaTeX runs in): the pooled front of the competitors with the
 * constant's exact curve, and one run's promises and realised outcomes. The figure CSVs hold only
 * ASCII, numbers and 0/1 flags, so pgfplots reads them as they are.
 */
final class Figures {

  /** One hue per rung, light (mean) to dark (P90). */
  private static final Map<String, String> RUNG_COLOURS =
      Map.of("mean", "86B6EF", "p75", "3987E5", "p80", "1C5CAB", "p90", "0D366B");

  private static final Map<String, String> BASE_MARKS =
      Map.of("constant", "*", "analogy", "square*", "regression", "triangle*");

  /** An extra's mark and colour, by name in alphabetical order (the figures' colour order). */
  private static final Map<String, String[]> EXTRA_STYLE =
      new TreeMap<>(
          Map.of(
              StudySummary.EXTRAS.get(0), new String[] {"triangle*", "BDBCB6"},
              StudySummary.EXTRAS.get(1), new String[] {"star", "E07B39"}));

  private static final String COLOURS =
      "\\definecolor{ink}{HTML}{1F1F1C}\\definecolor{muted}{HTML}{6F6E69}"
          + "\\definecolor{grid}{HTML}{E4E3DF}";

  private Figures() {}

  /** A figure: its name, its caption (LaTeX) and its files, file name to content. */
  record Figure(String name, String caption, Map<String, String> files) {}

  private static String rungColour(final String rung) {
    return "rung" + rung;
  }

  private static String colourDefinitions() {
    final StringBuilder colours = new StringBuilder(COLOURS);
    for (final String rung : StudySummary.RUNGS) {
      colours.append("\\definecolor{").append(rungColour(rung)).append("}{HTML}{")
          .append(RUNG_COLOURS.get(rung)).append('}');
    }
    EXTRA_STYLE.forEach(
        (name, style) ->
            colours.append("\\definecolor{").append(name.replace("-", "")).append("}{HTML}{")
                .append(style[1]).append('}'));
    return colours.toString();
  }

  private static String line(final List<String> cells) {
    return String.join(",", cells) + "\n";
  }

  // --- pooled front ---------------------------------------------------------------------------

  /**
   * Per competitor and extra judged in some run, its mean met share against its median promised
   * duration and cost (each over the run's shortest realised value), from the pooled competitors
   * table; on_front marks the pooled three-factor front of the competitors (the extras are drawn,
   * not counted). The constant's exact curve is drawn over the competitors' range of promised
   * duration.
   */
  static Figure pooledFront(
      final StudyRows rows, final Table competitors, final String identical, final String whole) {
    final List<Table.Row> judged =
        competitors.rows().stream().filter(row -> !Double.isNaN(row.number("met"))).toList();
    final List<String> front = pooledFront(judged);
    final StringBuilder points =
        new StringBuilder(
            line(
                List.of(
                    "row", "competitor", "extra", "base", "rung", "met", "promised_duration",
                    "promised_cost", "on_front")));
    for (int k = 0; k < judged.size(); k++) {
      final Table.Row row = judged.get(k);
      final String name = row.text("competitor");
      points.append(
          line(
              List.of(
                  String.valueOf(k),
                  name,
                  row.flag("extra") ? "1" : "0",
                  row.get("base") == null ? "none" : row.text("base"),
                  row.get("rung") == null ? "none" : row.text("rung"),
                  TableCsv.number(row.number("met")),
                  TableCsv.number(row.number("promised_duration_median")),
                  TableCsv.number(row.number("promised_cost_median")),
                  front.contains(name) ? "1" : "0")));
    }
    final double[] span =
        judged.stream().mapToDouble(row -> row.number("promised_duration_median")).toArray();
    final double low = 0.9 * Arrays.stream(span).min().orElse(Double.NaN);
    final double high = 1.05 * Arrays.stream(span).max().orElse(Double.NaN);
    final Table curve = StudyTables.constantCurve(rows);
    final StringBuilder curveCsv = new StringBuilder(line(curve.columns()));
    for (final Table.Row row : curve.rows()) {
      final double duration = row.number("promised_duration_median");
      if (duration >= low && duration <= high) {
        curveCsv.append(
            line(curve.columns().stream().map(column -> TableCsv.cell(row.get(column))).toList()));
      }
    }
    final String caption =
        "Pooled front of the main study: per competitor, its mean met share against its median"
            + " promised duration (left) and promised cost (right), each a multiple of the run's"
            + " shortest realised value. Shape: base guess; colour: calibration rung, light (mean)"
            + " to dark (P90). Line: the constant's curve, the constant guess at every factor in"
            + " steps of 0.02, pooled the same way (exact, since the schedule does not depend on"
            + " the factor); a point above it meets more than the constant with a promise of the"
            + " same size (the main result compares each competitor with the constant matched to"
            + " its median promised duration). Outlined: on the three-factor front of the pooled"
            + " values"
            + " (met, promised duration, promised cost), a supporting result. Extras (drawn, not"
            + " counted for the front): the uncalibrated regression guess and the probabilistic"
            + " approach."
            + Latex.label(identical.replace("values are identical", "points coincide"))
            + " "
            + whole
            + ".";
    final StringBuilder tex = new StringBuilder();
    tex.append("% fig:study-pooled-front: needs \\usepackage{pgfplots}, data in")
        .append(" study-pooled-front.csv and study-pooled-front-curve.csv\n");
    tex.append("\\begin{figure}[htbp]\n\\centering\n").append(colourDefinitions()).append('\n');
    tex.append("\\begin{tikzpicture}\n");
    final String axis =
        "width=0.28\\linewidth, height=0.28\\linewidth, scale only axis, ymin=-0.03, ymax=1.03,"
            + " grid=major, grid style={grid}, tick label style={font=\\scriptsize},"
            + " label style={font=\\scriptsize, align=center}, axis lines=left";
    for (final String objective : List.of("duration", "cost")) {
      final boolean left = objective.equals("duration");
      tex.append("\\begin{axis}[").append(axis);
      if (left) {
        tex.append(", name=duration, ylabel={Met share (mean over runs)}");
      } else {
        tex.append(", at={(duration.south east)}, anchor=south west, xshift=0.04\\linewidth,")
            .append(" yticklabels={}, legend cell align=left,")
            .append(" legend style={at={(1.04,0.5)}, anchor=west, draw=none, font=\\scriptsize}");
      }
      tex.append(", xlabel={Promised ").append(objective)
          .append(", median\\\\($\\times$ run's shortest realised)}]\n");
      tex.append("\\addplot[forget plot, no marks, color=muted, thick] table[x=promised_")
          .append(objective).append("_median, y=met, col sep=comma]")
          .append(" {study-pooled-front-curve.csv};\n");
      for (int k = 0; k < judged.size(); k++) {
        final Table.Row row = judged.get(k);
        final String name = row.text("competitor");
        final String mark;
        final String colour;
        if (row.flag("extra")) {
          mark = EXTRA_STYLE.get(name)[0];
          colour = name.replace("-", "");
        } else {
          mark = BASE_MARKS.get(row.text("base"));
          colour = rungColour(row.text("rung"));
        }
        final String outline =
            front.contains(name) ? "draw=ink, line width=1.1pt" : "draw=white, line width=0.5pt";
        tex.append("\\addplot[forget plot, only marks, mark=").append(mark)
            .append(", mark size=").append(mark.equals("star") ? "3pt" : "2.2pt")
            .append(", color=").append(colour).append(", mark options={").append(outline)
            .append("}, restrict expr to domain={\\thisrow{row}}{").append(k).append(':').append(k)
            .append("}] table[x=promised_").append(objective)
            .append(", y=met, col sep=comma] {study-pooled-front.csv}; % ").append(name)
            .append('\n');
      }
      if (!left) {
        tex.append(legend(judged));
      }
      tex.append("\\end{axis}\n");
    }
    tex.append("\\end{tikzpicture}\n");
    tex.append("\\caption{").append(caption).append("}\\label{fig:study-pooled-front}\n");
    tex.append("\\end{figure}\n");
    final Map<String, String> files = new LinkedHashMap<>();
    files.put("study-pooled-front.csv", points.toString());
    files.put("study-pooled-front-curve.csv", curveCsv.toString());
    files.put("study-pooled-front.tex", tex.toString());
    return new Figure("study-pooled-front", caption, files);
  }

  private static String legend(final List<Table.Row> judged) {
    final StringBuilder legend = new StringBuilder();
    for (final String base : StudySummary.BASES.keySet()) {
      legend.append("\\addlegendimage{only marks, mark=").append(BASE_MARKS.get(base))
          .append(", color=muted}\\addlegendentry{").append(Names.BASE_LABELS.get(base))
          .append("}\n");
    }
    for (final String rung : StudySummary.RUNGS) {
      legend.append("\\addlegendimage{only marks, mark=square*, color=").append(rungColour(rung))
          .append("}\\addlegendentry{").append(Names.RUNG_LABELS.get(rung)).append("}\n");
    }
    legend.append("\\addlegendimage{no marks, color=muted, thick}")
        .append("\\addlegendentry{Constant's curve}\n");
    for (final Table.Row row : judged) {
      if (row.flag("extra")) {
        final String name = row.text("competitor");
        legend.append("\\addlegendimage{only marks, mark=").append(EXTRA_STYLE.get(name)[0])
            .append(", color=").append(name.replace("-", "")).append("}\\addlegendentry{")
            .append(Latex.label(Names.competitorLabel(name))).append("}\n");
      }
    }
    legend.append("\\addlegendimage{only marks, mark=*, color=white, mark options={draw=ink,")
        .append(" line width=1.1pt}}\\addlegendentry{On the pooled three-factor front}\n");
    return legend.toString();
  }

  /** The competitors (not the extras) on the pooled three-factor front, in table order. */
  private static List<String> pooledFront(final List<Table.Row> judged) {
    final List<Table.Row> competitors = judged.stream().filter(row -> !row.flag("extra")).toList();
    final List<String> front = new ArrayList<>();
    for (final Table.Row row : competitors) {
      final double[] point = point(row);
      final boolean dominated =
          competitors.stream()
              .anyMatch(other -> other != row && dominates(point(other), point));
      if (!dominated) {
        front.add(row.text("competitor"));
      }
    }
    return front;
  }

  private static double[] point(final Table.Row row) {
    return new double[] {
      -row.number("met"),
      row.number("promised_duration_median"),
      row.number("promised_cost_median")
    };
  }

  private static boolean dominates(final double[] a, final double[] b) {
    boolean strictly = false;
    for (int i = 0; i < a.length; i++) {
      if (!(a[i] <= b[i])) {
        return false;
      }
      strictly |= a[i] < b[i];
    }
    return strictly;
  }

  // --- one run --------------------------------------------------------------------------------

  /**
   * One run: for each base, its plans' realised outcomes with the observed durations, the same at
   * every rung, and each rung's promises, the plan values times the rung's factor, flagged met
   * when the realised cost and duration are both at most the promise. One CSV row per (base, rung,
   * plan); {@code code} = 100 base + 10 rung + met picks a series in pgfplots.
   */
  static Figure oneRun(
      final RecordsStore store,
      final StudyRows rows,
      final StudyRows.RunKey chosen,
      final String identical) {
    final Map<String, RunRecord> records =
        store.readRun(store.runDir(chosen.benchmark(), chosen.run()));
    final StudySummary summary = rows.summaries().get(chosen);
    final List<String> bases = List.copyOf(StudySummary.BASES.keySet());
    final StringBuilder csv =
        new StringBuilder(
            line(
                List.of(
                    "base", "rung", "plan", "code", "promised_cost", "promised_duration",
                    "realised_cost", "realised_duration", "met")));
    final Map<String, String> missing = new LinkedHashMap<>();
    final double[] range = {
      Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
      Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY
    };
    for (int b = 0; b < bases.size(); b++) {
      final String base = bases.get(b);
      final RunRecord record = records.get(StudySummary.BASES.get(base));
      if (record == null || !record.isOk() || record.front().size() == 0) {
        missing.put(base, record == null ? "no record" : "failed: " + record.reason());
        continue;
      }
      final double[][] realised = record.front().realised();
      for (int r = 0; r < StudySummary.RUNGS.size(); r++) {
        final String rung = StudySummary.RUNGS.get(r);
        final double[][] promised =
            StudyJudging.promises(record, summary.factors().get(base).get(rung));
        for (int p = 0; p < realised.length; p++) {
          final boolean met =
              StudyJudging.atMost(realised[p][0], promised[p][0])
                  && StudyJudging.atMost(realised[p][1], promised[p][1]);
          csv.append(
              line(
                  List.of(
                      base,
                      rung,
                      String.valueOf(p),
                      String.valueOf(100 * b + 10 * r + (met ? 1 : 0)),
                      TableCsv.number(promised[p][0]), TableCsv.number(promised[p][1]),
                      TableCsv.number(realised[p][0]), TableCsv.number(realised[p][1]),
                      met ? "1" : "0")));
          for (final double[] point : List.of(promised[p], realised[p])) {
            range[0] = Math.min(range[0], point[0]);
            range[1] = Math.max(range[1], point[0]);
            range[2] = Math.min(range[2], point[1]);
            range[3] = Math.max(range[3], point[1]);
          }
        }
      }
    }
    final String scope = StudyAnalysis.covers(1, 1);
    final String caption =
        "One run of the main study ("
            + Latex.escape(chosen.benchmark())
            + ", run "
            + chosen.run()
            + "): for each base guess, its plans' realised outcomes with the observed durations"
            + " (dark dots), the same at every rung, and each rung's promises, the plan values"
            + " times the rung's factor (filled when the realised duration and cost are both at"
            + " most the promise, hollow when not)."
            + Latex.label(
                identical.replace("values are identical in every run", "promises coincide"))
            + " "
            + scope
            + ".";
    final StringBuilder tex = new StringBuilder();
    tex.append("% fig:study-one-run: needs \\usepackage{pgfplots}, data in study-one-run.csv\n");
    tex.append("\\begin{figure}[htbp]\n\\centering\n").append(colourDefinitions()).append('\n');
    tex.append("\\begin{tikzpicture}\n");
    final String limits = limits(range);
    for (int b = 0; b < bases.size(); b++) {
      final String base = bases.get(b);
      tex.append("\\begin{axis}[width=0.27\\linewidth, height=0.24\\linewidth, scale only axis,")
          .append(" grid=major, grid style={grid}, tick label style={font=\\scriptsize},")
          .append(" label style={font=\\scriptsize}, title style={font=\\scriptsize},")
          .append(" axis lines=left, xlabel={Cost}, title={")
          .append(Names.BASE_LABELS.get(base)).append("}").append(limits);
      if (b == 0) {
        tex.append(", name=base0, ylabel={Duration (days)}");
      } else {
        tex.append(", at={(base").append(b - 1).append(".south east)}, anchor=south west,")
            .append(" xshift=0.04\\linewidth, yticklabels={}, name=base").append(b);
      }
      if (b == bases.size() - 1) {
        tex.append(", legend cell align=left, legend style={at={(1.04,0.5)}, anchor=west,")
            .append(" draw=none, font=\\scriptsize}");
      }
      tex.append("]\n");
      if (missing.containsKey(base)) {
        tex.append("\\node[font=\\scriptsize, align=center] at (rel axis cs:0.5,0.5) {")
            .append(Latex.escape(missing.get(base))).append("};\n");
      } else {
        final String mark = BASE_MARKS.get(base);
        for (int r = 0; r < StudySummary.RUNGS.size(); r++) {
          final String colour = rungColour(StudySummary.RUNGS.get(r));
          final int code = 100 * b + 10 * r;
          tex.append(series(mark, colour, "fill=" + colour, code + 1, code + 1, "promised"));
          tex.append(series(mark, colour, "fill=white", code, code, "promised"));
        }
        tex.append(series("*", "ink", "fill=ink", 100 * b, 100 * b + 1, "realised"));
      }
      if (b == bases.size() - 1) {
        for (final String rung : StudySummary.RUNGS) {
          tex.append("\\addlegendimage{only marks, mark=square*, color=").append(rungColour(rung))
              .append("}\\addlegendentry{Promise at ").append(Names.RUNG_LABELS.get(rung))
              .append("}\n");
        }
        tex.append("\\addlegendimage{only marks, mark=square*, color=muted}")
            .append("\\addlegendentry{Filled: met}\n");
        tex.append("\\addlegendimage{only marks, mark=square*, color=muted,")
            .append(" mark options={fill=white}}\\addlegendentry{Hollow: not met}\n");
        tex.append("\\addlegendimage{only marks, mark=*, color=ink, mark size=1.2pt}")
            .append("\\addlegendentry{Realised}\n");
      }
      tex.append("\\end{axis}\n");
    }
    tex.append("\\end{tikzpicture}\n");
    tex.append("\\caption{").append(caption).append("}\\label{fig:study-one-run}\n");
    tex.append("\\end{figure}\n");
    final Map<String, String> files = new LinkedHashMap<>();
    files.put("study-one-run.csv", csv.toString());
    files.put("study-one-run.tex", tex.toString());
    return new Figure("study-one-run", caption, files);
  }

  /** One series of the one-run figure: the rows whose code is in [from, to]. */
  private static String series(
      final String mark,
      final String colour,
      final String fill,
      final int from,
      final int to,
      final String values) {
    return "\\addplot[forget plot, only marks, mark=" + mark + ", mark size="
        + (values.equals("realised") ? "1.2pt" : "1.8pt") + ", color=" + colour
        + ", mark options={" + fill + "}, restrict expr to domain={\\thisrow{code}}{" + from + ":"
        + to + "}] table[x=" + values + "_cost, y=" + values + "_duration, col sep=comma]"
        + " {study-one-run.csv};\n";
  }

  /** The shared axis limits of the one-run figure, with a 5% margin; none without data. */
  private static String limits(final double[] range) {
    if (!Double.isFinite(range[0])) {
      return ", xmin=0, xmax=1, ymin=0, ymax=1";
    }
    final double x = Math.max(range[1] - range[0], 1e-9) * 0.05;
    final double y = Math.max(range[3] - range[2], 1e-9) * 0.05;
    return String.format(
        Locale.ROOT,
        ", xmin=%s, xmax=%s, ymin=%s, ymax=%s",
        TableCsv.number(range[0] - x),
        TableCsv.number(range[1] + x),
        TableCsv.number(range[2] - y),
        TableCsv.number(range[3] + y));
  }
}
