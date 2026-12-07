package spsp.analysis;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import spsp.analysis.Latex.Column;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;
import spsp.study.StudySummary;

/**
 * Writes the study's analysis into one folder (what {@code spsp analyse} writes into {@code
 * --out}): every study table as CSV and LaTeX, the constant's exact curve as CSV, each figure as
 * CSV data plus a pgfplots {@code .tex}, and the fronts of the run the article draws ({@link
 * TypicalRun}) as CSV. Every caption states how many runs and benchmark instances it covers.
 * Labels are in English.
 */
public final class StudyAnalysis {

  private StudyAnalysis() {}

  /**
   * What {@link #write} wrote: the file paths, the tables by name, the run shown in the one-run
   * figure, each figure's caption and what the whole analysis covers.
   */
  public record Written(
      List<Path> paths,
      Map<String, Table> tables,
      StudyRows.RunKey figureRun,
      Map<String, String> captions,
      String scope) {}

  /** "540 runs of 18 benchmark instances": what every table and figure states it covers. */
  static String covers(final int runs, final int benchmarks) {
    return runs + " run" + (runs == 1 ? "" : "s") + " of " + benchmarks + " benchmark instance"
        + (benchmarks == 1 ? "" : "s");
  }

  /**
   * Writes every table and figure of the study stored in {@code store} into {@code out}.
   *
   * @param figureRun the run shown in the one-run figure; by default the first run of a T = 20
   *     benchmark instance in which every base succeeded and some competitor met part of its
   *     promises (else the first such run without that, else the first run in which every base
   *     succeeded, else the first)
   * @throws IllegalStateException when a run has no study summary or a stale one, or there are
   *     none
   */
  public static Written write(
      final RecordsStore store, final Path out, final Optional<StudyRows.RunKey> figureRun) {
    final StudyRows rows = StudyRows.collect(store);
    if (rows.competitors().isEmpty()) {
      throw new IllegalStateException("no study summaries under " + store.resultsDir());
    }
    final StudyRows.RunKey chosen = figureRun(rows, figureRun);
    final String whole =
        covers(
            rows.summaries().size(),
            (int)
                rows.competitors().stream()
                    .map(StudyRows.CompetitorRow::benchmark)
                    .distinct()
                    .count());
    final Table paired = StudyTables.pairedTests(rows);
    final Table gapTests = StudyTables.gapTests(rows);
    final Map<String, Rendered> rendered = new LinkedHashMap<>();
    rendered.put("study-gap", gapTables(rows, whole));
    rendered.put("study-gap-tests", gapTestTables(gapTests, whole));
    rendered.put("study-gap-summary", gapSummaryTables(gapTests, whole));
    rendered.put("study-competitors", competitorsTables(rows, false, whole));
    rendered.put("study-competitors-by-size", competitorsTables(rows, true, whole));
    rendered.put("study-hypervolume", hypervolumeTables(rows, whole));
    rendered.put("study-paired-tests", pairedTables(paired, whole));
    rendered.put("study-paired-summary", pairedSummaryTables(paired, whole));
    rendered.put("study-regret", regretTables(rows, whole));
    rendered.put("study-by-project", byProjectTables(rows, whole));
    final List<Path> paths = new ArrayList<>();
    final Map<String, Table> tables = new LinkedHashMap<>();
    try {
      Files.createDirectories(out);
      for (final Map.Entry<String, Rendered> entry : rendered.entrySet()) {
        final Table table = entry.getValue().table();
        paths.add(writeText(out.resolve(entry.getKey() + ".csv"), TableCsv.write(table)));
        paths.add(writeText(out.resolve(entry.getKey() + ".tex"), entry.getValue().latex()));
        tables.put(entry.getKey(), entry.getValue().table());
      }
      paths.add(
          writeText(
              out.resolve("study-constant-curve.csv"),
              TableCsv.write(StudyTables.constantCurve(rows))));
      final Map<String, String> captions = new LinkedHashMap<>();
      final Figures.Figure pooled =
          Figures.pooledFront(rows, tables.get("study-competitors"), identicalNote(rows), whole);
      final Figures.Figure oneRun = Figures.oneRun(store, rows, chosen, identicalNote(rows));
      for (final Figures.Figure figure : List.of(pooled, oneRun)) {
        captions.put(figure.name(), figure.caption());
        for (final Map.Entry<String, String> file : figure.files().entrySet()) {
          paths.add(writeText(out.resolve(file.getKey()), file.getValue()));
        }
      }
      paths.add(
          writeText(
              out.resolve(TypicalRun.FILE), TableCsv.write(TypicalRun.table(store, rows))));
      return new Written(paths, tables, chosen, captions, whole);
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Path writeText(final Path path, final String text) throws IOException {
    Files.writeString(path, text, StandardCharsets.UTF_8);
    return path;
  }

  private static StudyRows.RunKey figureRun(
      final StudyRows rows, final Optional<StudyRows.RunKey> given) {
    if (given.isPresent()) {
      final String name = Path.of(given.get().benchmark()).getFileName().toString();
      final StudyRows.RunKey key =
          new StudyRows.RunKey(
              name.endsWith(".conf") ? name.substring(0, name.length() - ".conf".length()) : name,
              given.get().run());
      if (!rows.summaries().containsKey(key)) {
        throw new IllegalArgumentException(
            "no stored " + key.benchmark() + " run " + key.run() + " with a study summary to draw");
      }
      return key;
    }
    final List<StudyRows.RunKey> keys = rows.summaries().keySet().stream().sorted().toList();
    final List<StudyRows.RunKey> everyOk =
        keys.stream()
            .filter(
                key -> {
                  final StudySummary summary = rows.summaries().get(key);
                  return summary.skipped().isEmpty()
                      && summary.bases().values().stream()
                          .allMatch(base -> RunRecord.OK.equals(base.status()));
                })
            .toList();
    final List<StudyRows.RunKey> t20 =
        everyOk.stream().filter(key -> StudyRows.benchmarkSize(key.benchmark())[0] == 20).toList();
    // a run in which some competitor meets part of its promises shows both met and not-met ones
    final List<StudyRows.RunKey> mixed =
        t20.stream()
            .filter(
                key ->
                    rows.summaries().get(key).competitors().values().stream()
                        .anyMatch(c -> c.met() > 0 && c.met() < 1))
            .toList();
    for (final List<StudyRows.RunKey> candidates : List.of(mixed, t20, everyOk, keys)) {
      if (!candidates.isEmpty()) {
        return candidates.get(0);
      }
    }
    throw new IllegalStateException("no run to draw");
  }

  // --- captions and LaTeX tables --------------------------------------------------------------

  private record Rendered(Table table, String latex) {}

  /**
   * Groups of competitors of one base whose factors are equal to 3 decimals: their promises, and
   * so every value of theirs, coincide in every run (the analogy's P75 and P80, both 2.000).
   */
  static List<List<String>> identicalCompetitors(final StudyRows rows) {
    final List<List<String>> groups = new ArrayList<>();
    if (rows.summaries().isEmpty()) {
      return groups;
    }
    rows.summaries().values().iterator().next().factors()
        .forEach(
            (base, rungs) -> {
              final Map<BigDecimal, List<String>> byFactor = new LinkedHashMap<>();
              rungs.forEach(
                  (rung, factor) ->
                      byFactor
                          .computeIfAbsent(
                              new BigDecimal(factor).setScale(3, RoundingMode.HALF_EVEN),
                              k -> new ArrayList<>())
                          .add(StudySummary.competitorName(base, rung)));
              byFactor.values().stream().filter(names -> names.size() > 1).forEach(groups::add);
            });
    return groups;
  }

  /**
   * " Analogy · P75 and Analogy · P80 have the same factor (2.000), so their values are identical
   * in every run; both are shown.", or "" when no factors coincide.
   */
  static String identicalNote(final StudyRows rows) {
    final List<List<String>> groups = identicalCompetitors(rows);
    if (groups.isEmpty()) {
      return "";
    }
    final Map<String, Map<String, Double>> factors =
        rows.summaries().values().iterator().next().factors();
    final List<String> notes = new ArrayList<>();
    for (final List<String> names : groups) {
      final String first = names.get(0);
      final int dash = first.indexOf('-');
      final double factor = factors.get(first.substring(0, dash)).get(first.substring(dash + 1));
      notes.add(
          names.stream().map(Names::competitorLabel).collect(Collectors.joining(" and "))
              + " have the same factor ("
              + Latex.number(factor, 3)
              + "), so their values are identical in every run; both are shown");
    }
    return " " + String.join("; ", notes) + ".";
  }

  private static Rendered competitorsTables(
      final StudyRows rows, final boolean bySize, final String whole) {
    final Table table = StudyTables.competitors(rows, bySize);
    final List<Column> columns = new ArrayList<>();
    if (bySize) {
      columns.add(new Column("$T$", "r", Latex.integer("T")));
      columns.add(new Column("$E$", "r", Latex.integer("E")));
    }
    columns.addAll(
        List.of(
            new Column("Competitor", "l", row -> Latex.label(row.text("label"))),
            new Column("Factor", "r", Latex.number("factor", 3)),
            new Column("Runs", "r", Latex.integer("runs")),
            new Column("Met", "r", Latex.number("met", 2)),
            new Column("Promised duration", "r", Latex.spread("promised_duration")),
            new Column("Promised cost", "r", Latex.spread("promised_cost")),
            new Column(
                "Real./prom. duration", "r", Latex.number("realised_over_promised_duration", 2)),
            new Column("On front", "r", Latex.number("on_front", 2)),
            new Column("Prom. dur./oracle", "r", Latex.spread("promise_against_ceiling"))));
    final String size =
        bySize ? " and by benchmark-instance size ($T$ tasks, $E$ employees)" : "";
    final String caption =
        "Main study competitors (base guess $\\times$ calibration rung)" + size + ". Met: share of"
            + " a front's plans whose realised duration and cost are both at most the promise (mean"
            + " over the ok runs). Promised duration and cost: median over plans of the promise"
            + " divided by the run's shortest realised value over every base (median [P25; P75]"
            + " over the ok runs). Real./prom.\\ duration: median over runs of each run's median"
            + " realised / promised duration. On front: share of runs in which the competitor is on"
            + " the run's three-factor front (a failed base counts as off it). Runs: runs judged,"
            + " failed ones included. Marked extra rows, not competitors: the uncalibrated"
            + " regression guess (factor 1) and the probabilistic approach (its own P90 promises),"
            + " judged against the same shortest values; an extra counts as on the front when no"
            + " competitor of the run dominates it. Prom.\\ dur./oracle: the promise against the"
            + " ceiling, the median promised duration over the oracle's shortest realised duration"
            + " in the run (median [P25; P75] over the ok runs with an oracle; the oracle plans"
            + " with the observed durations and is no competitor). The three-factor"
            + " front is a supporting result; the main result is the gaps against the matched"
            + " constant."
            + Latex.label(identicalNote(rows))
            + " "
            + whole
            + ".";
    final String label = bySize ? "tab:study-competitors-by-size" : "tab:study-competitors";
    return new Rendered(table, Latex.table(table, columns, caption, label, false));
  }

  private static Rendered hypervolumeTables(final StudyRows rows, final String whole) {
    final Table table = StudyTables.hypervolume(rows);
    final List<Column> columns =
        List.of(
            new Column("Schedules", "l", row -> Latex.label(row.text("label"))),
            new Column("Inst.", "r", Latex.integer("benchmarks")),
            new Column("Runs", "r", Latex.integer("runs")),
            new Column("Median", "r", Latex.number("hypervolume_median", 3)),
            new Column("P25", "r", Latex.number("hypervolume_p25", 3)),
            new Column("P75", "r", Latex.number("hypervolume_p75", 3)));
    final String caption =
        "Realised-outcome hypervolume ratio of each base guess, shared by its four calibration"
            + " rungs (they differ only in their promises), over the ok runs. Reference front of"
            + " each run: the non-dominated union of the three bases' realised fronts;"
            + " normalisation and reference point from those fronts (1 + 1/99 after per-run"
            + " normalisation). Extra row: the probabilistic approach, measured against"
            + " that same reference without being part of it, so its ratio can exceed 1. Inst.:"
            + " benchmark instances. "
            + whole
            + ".";
    return new Rendered(
        table, Latex.table(table, columns, caption, "tab:study-hypervolume", false));
  }

  private static Rendered regretTables(final StudyRows rows, final String whole) {
    final Table table = StudyTables.regret(rows);
    final long withOracle =
        rows.regret().stream()
            .map(r -> new StudyRows.RunKey(r.benchmark(), r.run()))
            .distinct()
            .count();
    final List<Column> columns =
        List.of(
            new Column("Base guess", "l", row -> Latex.label(row.text("label"))),
            new Column("Inst.", "r", Latex.integer("benchmarks")),
            new Column("Runs", "r", Latex.integer("runs")),
            new Column("Duration regret", "r", Latex.spread("duration")),
            new Column("Cost regret", "r", Latex.spread("cost")),
            new Column("Hypervolume regret", "r", Latex.spread("hypervolume")),
            new Column(
                "Beats oracle (D/C/HV)",
                "r",
                row ->
                    row.integer("beats_duration")
                        + "/"
                        + row.integer("beats_cost")
                        + "/"
                        + row.integer("beats_hypervolume")));
    final String caption =
        "Regret of each base guess against the oracle, which plans with the observed durations of"
            + " the bound issues as if known in advance: the ceiling of what planning could"
            + " achieve, not a competitor (Elmachtoub and Grigas, 2022). Regrets are"
            + " shared by a base's four calibration rungs. Duration regret: the base's shortest"
            + " realised duration over the oracle's; cost regret: its lowest realised cost over the"
            + " oracle's (1: as good as the oracle); hypervolume regret: 1 minus its realised-front"
            + " hypervolume over the oracle front's, both normalised per run over the three bases'"
            + " realised fronts and the oracle front, reference point 1 + 1/99 (0: as good as the"
            + " oracle). Median [P25; P75] over the runs in which the base and the oracle were both"
            + " ok, unclipped: NSGA-II is a heuristic, so a base can beat the oracle (a regret"
            + " below 1, or below 0 for the hypervolume); Beats oracle: the runs in which it did,"
            + " per regret. Runs: runs with a regret ("
            + withOracle
            + " runs had an oracle record; runs without one are left out). Inst.: benchmark"
            + " instances. "
            + whole
            + ".";
    return new Rendered(table, Latex.table(table, columns, caption, "tab:study-regret", false));
  }

  private static Rendered byProjectTables(final StudyRows rows, final String whole) {
    final Table table = StudyTables.byProject(rows);
    final List<Column> columns = new ArrayList<>();
    columns.add(Column.text("Source project", "l", "source_project"));
    columns.add(new Column("Runs", "r", Latex.integer("runs")));
    for (final String name : table.columns()) {
      if (Names.competitorOrder().contains(name)) {
        final int dash = name.indexOf('-');
        columns.add(
            new Column(
                Names.SHORT_BASES.get(name.substring(0, dash))
                    + " "
                    + Latex.escape(Names.RUNG_LABELS.get(name.substring(dash + 1))),
                "r",
                Latex.number(name, 2)));
      }
    }
    final int projects = table.size();
    final String caption =
        "Descriptive, with no tests: met share of each competitor per source project of the issues"
            + " bound to the run's tasks (mean over that project's ok runs). The calibration"
            + " factors are global, so a project whose issues overran more than the training"
            + " issues shows low met shares, and one that overran less shows high ones."
            + " Columns: C, A, R are the constant, analogy and regression base guesses at each"
            + " calibration rung. Runs: runs whose instance drew its issues from that project. "
            + projects
            + " source project"
            + (projects == 1 ? "" : "s")
            + "; "
            + whole
            + ".";
    return new Rendered(table, Latex.table(table, columns, caption, "tab:study-by-project", true));
  }

  private static final Map<String, String> METRIC_LABELS =
      Map.of("met", "Met share", "promised_duration", "Promised duration");

  private static Rendered pairedTables(final Table tests, final String whole) {
    final List<Column> columns =
        List.of(
            Column.text("Instance", "l", "benchmark"),
            new Column("Metric", "l", row -> METRIC_LABELS.get(row.text("metric"))),
            new Column("Comparison", "l", row -> Latex.label(row.text("comparison"))),
            new Column("Pairs", "r", Latex.integer("pairs")),
            new Column("Differing", "r", Latex.integer("differing")),
            new Column("$p$ (Holm)", "r", Latex.number("p_holm", 3)),
            new Column("$A_{12}$", "r", Latex.number("a12", 3)),
            Column.text("Outcome", "l", "outcome"));
    final int family = StudySummary.RUNGS.size() * Names.COMPARISONS.size();
    final String caption =
        "Supporting result (the main one is the gaps against the matched constant; this one"
            + " compares at equal rung, which mixes information with promise size). Paired"
            + " comparisons by run, at each calibration rung, of each base guess (analogy,"
            + " regression) against the constant: two-sided Wilcoxon signed-rank test, $p$"
            + " corrected by Holm over the "
            + family
            + " comparisons of each metric and benchmark instance, and Vargha--Delaney $A_{12}$,"
            + " the probability that the compared base is better (above 0.5 favours it). Met"
            + " share: higher is better; promised duration: lower is better. Outcome: the compared"
            + " base better, the same or worse (Holm $p < "
            + StudyTables.ALPHA
            + "$). Pairs: runs in which both bases succeeded; Differing: those whose two values"
            + " differ, the only ones the test uses; with fewer than "
            + Statistics.MIN_PAIRS
            + " differing pairs there is no test. "
            + whole
            + ".";
    return new Rendered(
        tests, Latex.table(tests, columns, caption, "tab:study-paired-tests", true));
  }

  private static List<Column> outcomeColumns(final List<String> outcomes) {
    return outcomes.stream()
        .map(
            outcome ->
                new Column(
                    Character.toUpperCase(outcome.charAt(0)) + outcome.substring(1),
                    "r",
                    Latex.integer(outcome)))
        .toList();
  }

  private static Rendered pairedSummaryTables(final Table tests, final String whole) {
    final Table table = StudyTables.pairedSummary(tests);
    final List<Column> columns = new ArrayList<>();
    columns.add(new Column("Metric", "l", row -> METRIC_LABELS.get(row.text("metric"))));
    columns.add(new Column("Comparison", "l", row -> Latex.label(row.text("comparison"))));
    columns.add(new Column("Inst.", "r", Latex.integer("benchmarks")));
    columns.addAll(outcomeColumns(StudyTables.OUTCOMES));
    final String caption =
        "Supporting result (the main one is the gaps against the matched constant). Number of"
            + " benchmark instances in which each base guess (analogy, regression) was better, the"
            + " same or worse than the constant at the same calibration rung (Holm $p < "
            + StudyTables.ALPHA
            + "$ in the paired Wilcoxon signed-rank test by run, direction from $A_{12}$), per"
            + " metric; details in the paired-comparisons table. "
            + whole
            + ".";
    return new Rendered(
        table, Latex.table(table, columns, caption, "tab:study-paired-summary", false));
  }

  private static final String MATCHED =
      "the matched constant is the constant guess with its factor scaled so that its median"
          + " promised duration equals the competitor's in the run; the schedule does"
          + " not depend on the factor, so this is exact, with no interpolation";

  private static final String COST_GAP_NOTE =
      "The cost gap is descriptive, not tested: matching on duration scales the constant's cost"
          + " promise with it, so a base whose front holds relatively longer plans for the same"
          + " cost gets a cost gap below 0 without promising cost more tightly.";

  private static Rendered gapTables(final StudyRows rows, final String whole) {
    final Table table = StudyTables.gap(rows);
    final List<Column> columns =
        List.of(
            new Column("Competitor", "l", row -> Latex.label(row.text("label"))),
            new Column("Inst.", "r", Latex.integer("benchmarks")),
            new Column("Runs", "r", Latex.integer("runs")),
            new Column("With gap", "r", Latex.integer("with_gap")),
            new Column("Matched factor", "r", Latex.spread("matched_factor")),
            new Column("Met-share gap", "r", Latex.spread("gap")),
            new Column("Cost gap", "r", Latex.spread("cost_gap")));
    final String caption =
        "Main result: each analogy and regression competitor against the matched constant, the"
            + " constant promising the same median duration; "
            + MATCHED
            + ". Met-share gap: the competitor's met share minus the matched constant's (above 0:"
            + " it meets its promises more often with a promise of the same duration). Cost gap:"
            + " its median promised cost minus the matched constant's, over the run's shortest"
            + " realised cost (below 0: it promises less cost for the same duration). "
            + COST_GAP_NOTE
            + " Matched factor: the constant's factor that matches it. Median [P25; P75] over the"
            + " runs with gaps. Runs: runs judged; With gap: those in which it and the constant are"
            + " ok. Marked extra rows: the uncalibrated regression guess and the probabilistic"
            + " approach, matched the same way. Inst.: benchmark instances. "
            + whole
            + ".";
    return new Rendered(table, Latex.table(table, columns, caption, "tab:study-gap", false));
  }

  private static Rendered gapTestTables(final Table tests, final String whole) {
    final List<Column> columns =
        List.of(
            Column.text("Instance", "l", "benchmark"),
            new Column("Competitor", "l", row -> Latex.label(row.text("label"))),
            new Column("With gap", "r", Latex.integer("with_gap")),
            new Column("Differing", "r", Latex.integer("differing")),
            new Column("Mean gap", "r", Latex.number("mean_gap", 3)),
            new Column("Above", "r", Latex.number("above", 2)),
            new Column("Below", "r", Latex.number("below", 2)),
            new Column("$p$ (Holm)", "r", Latex.number("p_holm", 3)),
            Column.text("Outcome", "l", "outcome"));
    final String caption =
        "Main result: per benchmark instance, the met-share gap of each analogy and regression"
            + " competitor against the matched constant ("
            + MATCHED
            + "), tested against 0 over its runs: one-sample two-sided Wilcoxon signed-rank test of"
            + " gap $\\neq 0$, $p$ corrected by Holm over the "
            + Names.gapCompetitors().size()
            + " competitors of each benchmark instance. Effect: the mean gap and the shares of the"
            + " runs whose gap is above 0 and below 0. Outcome: better (meets more often than the"
            + " constant promising the same median duration), the same or worse (Holm $p < "
            + StudyTables.ALPHA
            + "$, direction from the signed ranks). With gap: runs in which it and the constant are"
            + " ok; Differing: those with a gap other than 0, the only ones the test uses; with"
            + " fewer than "
            + Statistics.MIN_PAIRS
            + " of them there is no test (too few runs). "
            + whole
            + ".";
    return new Rendered(tests, Latex.table(tests, columns, caption, "tab:study-gap-tests", true));
  }

  private static Rendered gapSummaryTables(final Table tests, final String whole) {
    final Table table = StudyTables.gapSummary(tests);
    final List<Column> columns = new ArrayList<>();
    columns.add(new Column("Competitor", "l", row -> Latex.label(row.text("label"))));
    columns.add(new Column("Inst.", "r", Latex.integer("benchmarks")));
    columns.addAll(outcomeColumns(StudyTables.GAP_OUTCOMES));
    final String caption =
        "Main result: number of benchmark instances in which each analogy and regression"
            + " competitor met its promises more often than the constant promising the same median"
            + " duration (better), as often (same) or less often (worse): Holm $p < "
            + StudyTables.ALPHA
            + "$ in the one-sample Wilcoxon signed-rank test of its met-share gap against the"
            + " matched constant over the runs, direction from the signed ranks; too few runs:"
            + " fewer than "
            + Statistics.MIN_PAIRS
            + " runs with a gap other than 0. Details in the gap-tests table. "
            + whole
            + ".";
    return new Rendered(
        table, Latex.table(table, columns, caption, "tab:study-gap-summary", false));
  }
}
