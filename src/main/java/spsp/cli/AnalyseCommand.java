package spsp.cli;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import spsp.analysis.StudyAnalysis;
import spsp.analysis.StudyRows;
import spsp.analysis.Table;
import spsp.data.Repo;
import spsp.study.RecordsStore;

/**
 * {@code spsp analyse [--results DIR] [--out DIR] [--figure-benchmark NAME --figure-run N]}: every
 * study table and figure ({@link StudyAnalysis}) from the stored records and study summaries into
 * {@code --out} (default {@code <results>/study-analysis}), then the main tables and the files
 * written.
 */
final class AnalyseCommand implements CommandRunner {

  @Override
  public void run(final Arguments arguments) throws Exception {
    final Optional<String> figureBenchmark = arguments.string("figure-benchmark");
    final Optional<Integer> figureRun = arguments.integer("figure-run");
    if (figureBenchmark.isPresent() != figureRun.isPresent()) {
      throw new UsageException("--figure-benchmark and --figure-run go together");
    }
    final Path results = arguments.path("results").orElse(Repo.resultsDir());
    final Path out = arguments.path("out").orElse(results.resolve(Repo.STUDY_ANALYSIS));
    final Optional<StudyRows.RunKey> figure =
        figureBenchmark.map(benchmark -> new StudyRows.RunKey(benchmark, figureRun.orElseThrow()));
    final StudyAnalysis.Written written;
    try {
      written = StudyAnalysis.write(new RecordsStore(results), out, figure);
    } catch (final IllegalStateException | IllegalArgumentException e) {
      // a run without a study summary or with a stale one, no summaries at all, or a figure run
      // that has none: the message says what to run
      throw new CommandFailedException("analyse: " + e.getMessage());
    }
    print(written, System.out);
  }

  /** The main tables, then the run of the one-run figure and the files written. */
  static void print(final StudyAnalysis.Written written, final PrintStream out) {
    out.println("study analysis of " + written.scope());
    out.println("main result, the gaps against the matched constant:");
    out.print(
        text(
            written.tables().get("study-gap"),
            List.of(
                "label", "runs", "with_gap", "matched_factor_median", "gap_median", "gap_p25",
                "gap_p75", "cost_gap_median")));
    out.print(text(written.tables().get("study-gap-summary"), Set.of("competitor")));
    out.println("supporting results:");
    out.print(
        text(
            written.tables().get("study-competitors"),
            List.of(
                "label", "factor", "runs", "failed", "met", "promised_duration_median",
                "promised_cost_median", "realised_over_promised_duration", "on_front")));
    out.print(text(written.tables().get("study-hypervolume"), Set.of("schedule", "extra")));
    out.print(text(written.tables().get("study-paired-summary"), Set.of("base", "reference")));
    out.println("against the oracle, the ceiling:");
    out.print(
        text(
            written.tables().get("study-regret"),
            List.of(
                "label", "runs", "without_oracle", "duration_median", "cost_median",
                "hypervolume_median", "beats_duration", "beats_cost", "beats_hypervolume")));
    out.println(
        "one-run figure drawn from "
            + written.figureRun().benchmark()
            + " run "
            + written.figureRun().run());
    written.paths().forEach(out::println);
  }

  private static String text(final Table table, final Set<String> dropped) {
    return text(table, table.columns().stream().filter(c -> !dropped.contains(c)).toList());
  }

  /** Some columns of a table as right-aligned text, numbers to 3 decimals. */
  static String text(final Table table, final List<String> columns) {
    final List<List<String>> lines = new ArrayList<>();
    lines.add(columns);
    for (final Table.Row row : table.rows()) {
      lines.add(columns.stream().map(column -> cell(row.get(column))).toList());
    }
    final int[] widths = new int[columns.size()];
    for (final List<String> line : lines) {
      for (int i = 0; i < widths.length; i++) {
        widths[i] = Math.max(widths[i], line.get(i).length());
      }
    }
    final StringBuilder text = new StringBuilder();
    for (final List<String> line : lines) {
      for (int i = 0; i < widths.length; i++) {
        text.append(i == 0 ? "" : " ")
            .append(" ".repeat(widths[i] - line.get(i).length()))
            .append(line.get(i));
      }
      text.append(System.lineSeparator());
    }
    return text.toString();
  }

  private static String cell(final Object value) {
    if (value == null) {
      return "NaN";
    }
    if (value instanceof Double number) {
      return Double.isNaN(number) ? "NaN" : String.format(Locale.ROOT, "%.3f", number);
    }
    return value.toString();
  }
}
