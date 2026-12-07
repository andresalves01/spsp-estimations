package spsp.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import spsp.App;
import spsp.data.TccData;
import spsp.study.Calibration;
import spsp.study.Grid;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;
import spsp.study.StudyJudging;
import spsp.study.StudySummary;

/**
 * {@code spsp summarise-study} and {@code spsp analyse} end to end on a tiny real grid: one small
 * benchmark instance, two runs, 2,000 evaluations. NSGA-II is stochastic, so these check what the
 * files hold and how they relate to the records.
 */
class StudyCommandsTest {

  private static final String SMALL = "inst10-5-10-5";
  private static final List<Integer> RUNS = List.of(0, 1);
  private static final int EVALUATIONS = 2_000;

  /** The constant's and the regression's records of both runs, made once and copied per test. */
  @TempDir static Path grid;

  @TempDir Path results;

  @BeforeAll
  static void runTheGrid() {
    runGrid(grid, List.of("constant", "regression"));
  }

  private static void runGrid(final Path folder, final List<String> approaches) {
    new Grid(List.of(SMALL), RUNS, approaches, EVALUATIONS, folder, 2)
        .run(new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
  }

  private void copyTheGrid() throws IOException {
    try (Stream<Path> paths = Files.walk(grid)) {
      for (final Path path : paths.toList()) {
        final Path target = results.resolve(grid.relativize(path).toString());
        if (Files.isDirectory(path)) {
          Files.createDirectories(target);
        } else {
          Files.copy(path, target);
        }
      }
    }
  }

  private record Outcome(int exitCode, String out, String err) {}

  /** Runs the launcher, capturing what the command prints (commands print to System.out). */
  private static Outcome launch(final String... args) {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    final ByteArrayOutputStream err = new ByteArrayOutputStream();
    final PrintStream outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
    final PrintStream systemOut = System.out;
    final int code;
    System.setOut(outStream);
    try {
      code = App.run(args, outStream, new PrintStream(err, true, StandardCharsets.UTF_8));
    } finally {
      System.setOut(systemOut);
    }
    return new Outcome(
        code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
  }

  /** Every file under {@code folder} (relative path) with its content. */
  private static Map<String, String> files(final Path folder) {
    try (Stream<Path> paths = Files.walk(folder)) {
      final Map<String, String> files = new TreeMap<>();
      for (final Path path : paths.filter(Files::isRegularFile).toList()) {
        files.put(folder.relativize(path).toString(), Files.readString(path));
      }
      return files;
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Outcome summariseStudy() {
    return launch("summarise-study", "--results", results.toString());
  }

  /** {@code spsp analyse} of the results into {@code <results>/out}. */
  private Outcome analyse() {
    return launch(
        "analyse", "--results", results.toString(), "--out", results.resolve("out").toString());
  }

  // --- summarise-study ----------------------------------------------------------------------

  @Test
  void everyRunGetsAStudySummaryOfTheStoredBasesWithoutOptimising() throws IOException {
    copyTheGrid();
    final Map<String, String> records = files(results);

    final Outcome outcome = summariseStudy();

    assertEquals(0, outcome.exitCode(), outcome.err());
    final RecordsStore store = new RecordsStore(results);
    // nothing but the study summaries is written: no record is optimised again or rewritten
    final Map<String, String> after = files(results);
    final Map<String, String> added = new LinkedHashMap<>(after);
    added.keySet().removeAll(records.keySet());
    records.forEach((path, json) -> assertEquals(json, after.get(path), path));
    assertEquals(
        Set.of(
            Path.of(SMALL, "run-00", RecordsStore.STUDY_SUMMARY).toString(),
            Path.of(SMALL, "run-01", RecordsStore.STUDY_SUMMARY).toString()),
        added.keySet());

    final Map<String, Map<String, Double>> factors =
        Calibration.factors(TccData.load().training());
    for (final int run : RUNS) {
      final StudySummary summary = store.readStudySummary(store.runDir(SMALL, run)).orElseThrow();
      assertEquals(SMALL, summary.benchmark());
      assertEquals(run, summary.run());
      assertEquals(StudySummary.SCHEMA, summary.schema());
      assertEquals(Map.of("analogy", "no analogy record in this run"), summary.skipped());
      final Set<String> expected = new HashSet<>();
      for (final String base : List.of("constant", "regression")) {
        for (final String rung : StudySummary.RUNGS) {
          expected.add(base + "-" + rung);
        }
      }
      assertEquals(expected, summary.competitors().keySet());
      assertEquals(factors, summary.factors());

      final RunRecord regression = store.read(store.recordPath(SMALL, run, "regression"));
      final double factor = factors.get("regression").get("p80");
      final StudySummary.Competitor p80 = summary.competitors().get("regression-p80");
      assertEquals(factor, p80.factor(), 1e-12);
      assertEquals(metShare(regression.front(), factor), p80.met(), 1e-12);
      // the gap is stored: 0 for the constant's own rungs, against its curve for the others
      for (final String rung : StudySummary.RUNGS) {
        final StudySummary.Competitor constant = summary.competitors().get("constant-" + rung);
        if (constant.isJudged()) {
          assertEquals(0.0, constant.gap(), 1e-12, rung);
        }
      }
      assertFalse(summary.front().isEmpty());
      for (final String name : summary.front()) {
        assertTrue(summary.competitors().get(name).onFront(), name);
      }
    }
  }

  @Test
  void theAnalogyJoinsOnceItsRecordsExist() throws IOException {
    copyTheGrid();
    assertEquals(0, summariseStudy().exitCode());
    runGrid(results, List.of("analogy"));

    assertEquals(0, summariseStudy().exitCode());

    final RecordsStore store = new RecordsStore(results);
    for (final int run : RUNS) {
      final StudySummary summary = store.readStudySummary(store.runDir(SMALL, run)).orElseThrow();
      assertEquals(Map.of(), summary.skipped());
      assertEquals(12, summary.competitors().size());
    }
  }

  @Test
  void theCommandPrintsTheFactorsEachCompetitorAndWhatWasSkipped() throws IOException {
    copyTheGrid();

    final Outcome outcome = summariseStudy();

    assertEquals(0, outcome.exitCode(), outcome.err());
    final Map<String, Map<String, Double>> factors =
        Calibration.factors(TccData.load().training());
    final String regression =
        factors.get("regression").entrySet().stream()
            .map(e -> String.format(Locale.ROOT, "%s %.3f", e.getKey(), e.getValue()))
            .collect(Collectors.joining(", "));
    assertTrue(outcome.out().contains("regression: " + regression + "\n"), outcome.out());
    final String judged =
        ": met \\d\\.\\d\\d, (median met-share gap [+-]\\d\\.\\d\\d in \\d runs|no met-share gap),"
            + " on the front in \\d of 2 runs";
    for (final String base : List.of("constant", "regression")) {
      for (final String rung : StudySummary.RUNGS) {
        final String name = base + "-" + rung;
        assertTrue(
            outcome.out().lines().anyMatch(line -> line.matches("  " + name + judged)),
            name + " missing:\n" + outcome.out());
      }
    }
    assertTrue(
        outcome
            .out()
            .contains("  analogy: skipped in 2 runs (no analogy record), failed in 0 runs"),
        outcome.out());
    assertTrue(
        outcome.out().contains(
            "regret against the oracle skipped in 2 of 2 runs (no oracle record in this run)"),
        outcome.out());
    assertTrue(outcome.out().contains("2 study summaries written under " + results));
  }

  @Test
  void onlyTheNamedBenchmarkInstancesAreSummarised() throws IOException {
    copyTheGrid();

    final Outcome outcome =
        launch(
            "summarise-study", "--results", results.toString(), "--benchmarks", "inst20-5-10-5");

    assertEquals(0, outcome.exitCode(), outcome.err());
    assertTrue(outcome.out().contains("0 study summaries written"), outcome.out());
    assertTrue(Files.notExists(new RecordsStore(results).studySummaryPath(SMALL, 0)));
  }

  // --- analyse ------------------------------------------------------------------------------

  /** The tables written as CSV and LaTeX. */
  private static final List<String> TABLES =
      List.of(
          "study-gap", "study-gap-tests", "study-gap-summary", "study-competitors",
          "study-competitors-by-size", "study-hypervolume", "study-paired-tests",
          "study-paired-summary", "study-regret", "study-by-project");

  /** Every file of the analysis but the tables: the curve, the two figures' data and pgfplots. */
  private static final List<String> FIGURE_FILES =
      List.of(
          "study-constant-curve.csv", "study-pooled-front.csv", "study-pooled-front-curve.csv",
          "study-pooled-front.tex", "study-one-run.csv", "study-one-run.tex");

  @Test
  void analyseWritesEveryStudyTableAndFigureFromASmallRealGrid() throws IOException {
    copyTheGrid();
    runGrid(results, List.of("analogy", "probabilistic", "oracle"));
    assertEquals(0, summariseStudy().exitCode());
    final Path out = results.resolve("out");

    final Outcome outcome =
        launch("analyse", "--results", results.toString(), "--out", out.toString());

    assertEquals(0, outcome.exitCode(), outcome.err());
    final List<String> expected = new ArrayList<>(FIGURE_FILES);
    TABLES.forEach(table -> expected.addAll(List.of(table + ".csv", table + ".tex")));
    for (final String name : expected) {
      assertTrue(Files.size(out.resolve(name)) > 0, name);
      assertTrue(outcome.out().contains(out.resolve(name).toString()), name);
    }
    final List<Map<String, String>> curve = csv(out.resolve("study-constant-curve.csv"));
    assertEquals(
        List.of("factor", "runs", "met", "promised_duration_median", "promised_cost_median"),
        List.copyOf(curve.get(0).keySet()));
    assertTrue(curve.stream().allMatch(row -> row.get("runs").equals("2")));
    for (final String table : TABLES) {
      assertTrue(
          Files.readString(out.resolve(table + ".tex")).contains("2 runs of 1 benchmark instance"),
          table);
    }
    // beside the oracle's records, the regret and by-project tables have rows
    assertEquals(3, csv(out.resolve("study-regret.csv")).size());
    assertTrue(csv(out.resolve("study-by-project.csv")).size() >= 1);
    assertTrue(
        csv(out.resolve("study-competitors.csv")).stream()
            .anyMatch(row -> !row.get("promise_against_ceiling_median").isEmpty()));
    assertTrue(outcome.out().contains("study analysis of 2 runs of 1 benchmark instance"));
    assertTrue(outcome.out().contains("one-run figure drawn from " + SMALL + " run "));
  }

  @Test
  void aRunWithoutAStudySummaryIsRefusedWithAHintToSummariseFirst() throws IOException {
    copyTheGrid();
    final Path out = results.resolve("out");

    final Outcome outcome =
        launch("analyse", "--results", results.toString(), "--out", out.toString());

    assertEquals(App.EXIT_FAILED, outcome.exitCode());
    assertTrue(outcome.err().contains("has no study summary"), outcome.err());
    assertTrue(outcome.err().contains("run `spsp summarise-study` first"), outcome.err());
    assertTrue(Files.notExists(out));
  }

  @Test
  void aStudySummaryThatNoLongerMatchesItsRecordsIsRefusedWithAHintToSummariseAgain()
      throws IOException {
    copyTheGrid();
    assertEquals(0, summariseStudy().exitCode());
    runGrid(results, List.of("analogy"));

    final Outcome outcome = analyse();

    assertEquals(App.EXIT_FAILED, outcome.exitCode());
    assertTrue(outcome.err().contains("does not match the records"), outcome.err());
    assertTrue(outcome.err().contains("run `spsp summarise-study` again"), outcome.err());
  }

  @Test
  void aStudySummaryOfAnOlderSchemaIsRefusedWithAHintToSummariseAgain() throws IOException {
    copyTheGrid();
    assertEquals(0, summariseStudy().exitCode());
    final Path summary = new RecordsStore(results).studySummaryPath(SMALL, 1);
    final String json = Files.readString(summary);
    final String older =
        json.replaceFirst("\"schema\"\\s*:\\s*" + StudySummary.SCHEMA, "\"schema\": 5");
    assertNotEquals(json, older);
    Files.writeString(summary, older);

    final Outcome outcome = analyse();

    assertEquals(App.EXIT_FAILED, outcome.exitCode());
    assertTrue(outcome.err().contains("older schema"), outcome.err());
    assertTrue(outcome.err().contains("run `spsp summarise-study` again"), outcome.err());
  }

  @Test
  void theFigureBenchmarkAndRunGoTogether() throws IOException {
    copyTheGrid();
    assertEquals(0, summariseStudy().exitCode());
    final String folder = results.toString();

    final Outcome alone = launch("analyse", "--results", folder, "--figure-run", "1");
    assertEquals(App.EXIT_MISUSE, alone.exitCode());
    assertTrue(
        alone.err().contains("--figure-benchmark and --figure-run go together"), alone.err());
    assertEquals(
        App.EXIT_MISUSE,
        launch("analyse", "--results", folder, "--figure-benchmark", SMALL).exitCode());
  }

  @Test
  void theFigureRunPicksTheOneRunFigureAndTheBenchmarkMayBeAConfPath() throws IOException {
    copyTheGrid();
    assertEquals(0, summariseStudy().exitCode());
    final String conf = Path.of("data", "instances", SMALL + ".conf").toString();

    final Outcome outcome =
        launch(
            "analyse", "--results", results.toString(), "--figure-benchmark", conf,
            "--figure-run", "1");

    assertEquals(0, outcome.exitCode(), outcome.err());
    // without --out the analysis goes into <results>/study-analysis
    final Path oneRun = results.resolve("study-analysis").resolve("study-one-run.tex");
    assertTrue(Files.readString(oneRun).contains(SMALL + ", run 1"));
    assertTrue(outcome.out().contains("one-run figure drawn from " + SMALL + " run 1"));

    final Outcome missing =
        launch(
            "analyse", "--results", results.toString(), "--figure-benchmark", SMALL,
            "--figure-run", "7");
    assertEquals(App.EXIT_FAILED, missing.exitCode());
    assertTrue(missing.err().contains(SMALL + " run 7"), missing.err());
  }

  /** The rows of a CSV as written (quoted cells unquoted), column to cell. */
  private static List<Map<String, String>> csv(final Path path) throws IOException {
    final List<String> lines = Files.readAllLines(path);
    final List<String> columns = cells(lines.get(0));
    final List<Map<String, String>> rows = new ArrayList<>();
    for (final String line : lines.subList(1, lines.size())) {
      final List<String> cells = cells(line);
      final Map<String, String> row = new LinkedHashMap<>();
      for (int i = 0; i < columns.size(); i++) {
        row.put(columns.get(i), cells.get(i));
      }
      rows.add(row);
    }
    return rows;
  }

  private static List<String> cells(final String line) {
    final List<String> cells = new ArrayList<>();
    final StringBuilder cell = new StringBuilder();
    boolean quoted = false;
    for (int i = 0; i < line.length(); i++) {
      final char c = line.charAt(i);
      if (quoted && c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
        cell.append('"');
        i++;
      } else if (c == '"') {
        quoted = !quoted;
      } else if (c == ',' && !quoted) {
        cells.add(cell.toString());
        cell.setLength(0);
      } else {
        cell.append(c);
      }
    }
    cells.add(cell.toString());
    return cells;
  }

  /** The share of the front's plans whose realised values are within factor x their promises. */
  private static double metShare(final RunRecord.Front front, final double factor) {
    int met = 0;
    for (int p = 0; p < front.size(); p++) {
      boolean all = true;
      for (int k = 0; k < 2; k++) {
        all &= StudyJudging.atMost(front.realised()[p][k], front.promises()[p][k] * factor);
      }
      met += all ? 1 : 0;
    }
    return met / (double) front.size();
  }
}
