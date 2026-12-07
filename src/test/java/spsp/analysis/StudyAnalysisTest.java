package spsp.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static spsp.analysis.StudyFixture.BENCH;
import static spsp.analysis.StudyFixture.front;
import static spsp.analysis.StudyFixture.points;
import static spsp.analysis.StudyFixture.same;
import static spsp.analysis.StudyFixture.writeRun;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import spsp.data.Repo;
import spsp.study.RecordsStore;

/**
 * Writing the study's tables (CSV and LaTeX) and figures (CSV data and a pgfplots {@code .tex})
 * from a hand-made study of 2 runs of 1 benchmark instance, in which the analogy's P75 and P80
 * have the same factor.
 */
class StudyAnalysisTest {

  /** The tables written as CSV and LaTeX, the main result first. */
  static final List<String> TABLES =
      List.of(
          "study-gap", "study-gap-tests", "study-gap-summary", "study-competitors",
          "study-competitors-by-size", "study-hypervolume", "study-paired-tests",
          "study-paired-summary", "study-regret", "study-by-project");

  private static final double EPS = 1e-12;

  @TempDir Path results;
  @TempDir Path out;

  private StudyAnalysis.Written written;

  /** {@link StudyFixture#FACTORS} with the analogy's P75 raised to its P80, 2. */
  private static Map<String, Map<String, Double>> identicalAnalogy() {
    final Map<String, Map<String, Double>> factors = new LinkedHashMap<>();
    StudyFixture.FACTORS.forEach((base, rungs) -> factors.put(base, new LinkedHashMap<>(rungs)));
    factors.get("analogy").put("p75", 2.0);
    return factors;
  }

  /**
   * Two runs. Factor-1 plans (cost, duration): the constant and the analogy promise (10, 10) twice
   * and realise (12, 12) and (18, 18); the regression promises (6, 8) twice and realises (9, 15);
   * the probabilistic approach promises (15, 15) and realises it; the oracle realises (8, 8).
   * Shortest realised: cost 9, duration 12.
   */
  @BeforeEach
  void study() {
    final RecordsStore store = new RecordsStore(results);
    for (int run = 0; run < 2; run++) {
      final StudyFixture.Plans constant = front(same(10, 2), points(12, 12, 18, 18));
      final Map<String, StudyFixture.Plans> fronts = new LinkedHashMap<>();
      fronts.put("constant", constant);
      fronts.put("analogy", constant);
      fronts.put("regression", front(points(6, 8, 6, 8), points(9, 15, 9, 15)));
      fronts.put("probabilistic", front(same(15), same(15)));
      fronts.put("oracle", front(same(8), same(8)));
      writeRun(store, BENCH, run, fronts, identicalAnalogy());
    }
    written = StudyAnalysis.write(store, out, Optional.of(new StudyRows.RunKey(BENCH, 1)));
  }

  private String read(final String name) throws IOException {
    return Files.readString(out.resolve(name), StandardCharsets.UTF_8);
  }

  private static String header(final Path csv) throws IOException {
    return Files.readAllLines(csv, StandardCharsets.UTF_8).get(0);
  }

  private List<Map<String, String>> csv(final String name) throws IOException {
    final List<String> lines = Files.readAllLines(out.resolve(name), StandardCharsets.UTF_8);
    final String[] columns = lines.get(0).split(",");
    final List<Map<String, String>> rows = new ArrayList<>();
    for (final String line : lines.subList(1, lines.size())) {
      final String[] cells = line.split(",", -1);
      final Map<String, String> row = new LinkedHashMap<>();
      for (int i = 0; i < columns.length; i++) {
        row.put(columns[i], cells[i]);
      }
      rows.add(row);
    }
    return rows;
  }

  private static Map<String, String> where(
      final List<Map<String, String>> rows, final String column, final String value) {
    return rows.stream().filter(row -> row.get(column).equals(value)).findFirst().orElseThrow();
  }

  @Test
  void everyTableAndFigureFileIsWritten() {
    final List<String> expected = new ArrayList<>();
    for (final String table : TABLES) {
      expected.add(table + ".csv");
      expected.add(table + ".tex");
    }
    expected.addAll(
        List.of(
            "study-constant-curve.csv", "study-pooled-front.csv", "study-pooled-front-curve.csv",
            "study-pooled-front.tex", "study-one-run.csv", "study-one-run.tex",
            "study-typical-run.csv"));
    for (final String name : expected) {
      assertTrue(Files.isRegularFile(out.resolve(name)), name);
      assertTrue(written.paths().contains(out.resolve(name)), name);
    }
    assertEquals(expected.size(), written.paths().size());
  }

  /** The study CSVs that article-assets reads keep the columns of its test inputs. */
  @Test
  void theCsvColumnsAreThoseTheArticleAssetsRead() throws IOException {
    final Path study = Repo.root().resolve("src/test/resources/article-assets/study");
    try (var csvs = Files.list(study)) {
      for (final Path csv : csvs.sorted().toList()) {
        final String name = csv.getFileName().toString();
        assertEquals(header(csv), header(out.resolve(name)), name);
      }
    }
  }

  @Test
  void theCsvValuesArePandasLike() throws IOException {
    final Map<String, String> p80 =
        where(csv("study-competitors.csv"), "competitor", "regression-p80");
    assertEquals("Regression · P80", p80.get("label"));
    assertEquals("False", p80.get("extra"));
    assertEquals("2.0", p80.get("factor"));
    assertEquals("2", p80.get("runs"));
    assertEquals("1.0", p80.get("met"));
    final Map<String, String> probabilistic =
        where(csv("study-competitors.csv"), "competitor", "probabilistic");
    assertEquals("True", probabilistic.get("extra"));
    assertEquals("", probabilistic.get("base"));
    assertEquals("", probabilistic.get("factor"));
  }

  @Test
  void theFiguresDefineTheExtrasColoursInOneOrderEveryTime() throws IOException {
    // Map.of iterates in an order that changes from one JVM to the next
    for (final String figure : List.of("study-pooled-front.tex", "study-one-run.tex")) {
      assertTrue(
          read(figure)
              .contains(
                  "\\definecolor{probabilistic}{HTML}{E07B39}"
                      + "\\definecolor{regressionuncalibrated}{HTML}{BDBCB6}"),
          figure);
    }
  }

  @Test
  void everyCaptionStatesWhatItCovers() throws IOException {
    for (final String table : TABLES) {
      assertTrue(read(table + ".tex").contains("2 runs of 1 benchmark instance."), table);
    }
    assertTrue(read("study-pooled-front.tex").contains("2 runs of 1 benchmark instance."));
    assertTrue(read("study-one-run.tex").contains("1 run of 1 benchmark instance."));
    assertEquals("2 runs of 1 benchmark instance", written.scope());
  }

  @Test
  void theLatexTablesUseBooktabsAndEnglishLabels() throws IOException {
    final String competitors = read("study-competitors.tex");
    assertTrue(competitors.startsWith("% tab:study-competitors: needs \\usepackage{booktabs}\n"));
    assertTrue(competitors.contains("\\toprule"));
    assertTrue(competitors.contains("Regression $\\cdot$ P80 & 2.000 & 2 & 1.00 &"));
    assertTrue(competitors.contains("\\label{tab:study-competitors}"));
    for (final String table :
        List.of("study-gap-tests", "study-paired-tests", "study-by-project")) {
      assertTrue(read(table + ".tex").contains("\\begin{longtable}"), table);
    }
    assertTrue(read("study-gap.tex").contains("\\begin{tabular}"));
    assertTrue(read("study-by-project.tex").contains("R P80"));
  }

  @Test
  void theAnalogysP75AndP80AreBothShownAndTheCaptionsSayTheyAreIdentical() throws IOException {
    final List<Object> competitors = written.tables().get("study-competitors").column("competitor");
    assertTrue(competitors.contains("analogy-p75") && competitors.contains("analogy-p80"));
    final String note =
        "Analogy $\\cdot$ P75 and Analogy $\\cdot$ P80 have the same factor (2.000), so their"
            + " values are identical in every run; both are shown.";
    assertTrue(read("study-competitors.tex").contains(note));
    assertTrue(read("study-competitors-by-size.tex").contains(note));
    assertTrue(read("study-pooled-front.tex").contains("their points coincide in every run"));
    assertTrue(read("study-one-run.tex").contains("their promises coincide"));
  }

  @Test
  void thePooledFrontFigureHoldsEachJudgedCompetitorAndThePooledFront() throws IOException {
    final List<Map<String, String>> points = csv("study-pooled-front.csv");
    assertEquals(14, points.size()); // 12 competitors and 2 extras
    // regression at P80 promises (12, 16) and meets both plans: met 1, duration 16 / 12, cost
    // 12 / 9
    final Map<String, String> p80 = where(points, "competitor", "regression-p80");
    assertEquals(1.0, Double.parseDouble(p80.get("met")), EPS);
    assertEquals(16.0 / 12, Double.parseDouble(p80.get("promised_duration")), EPS);
    assertEquals(12.0 / 9, Double.parseDouble(p80.get("promised_cost")), EPS);
    // the pooled front of the competitors (met, promised duration, promised cost): the
    // regression's mean (shortest promise), the constant's P75 (met 0.5 at duration 15 / 12) and
    // the regression's P80; the extras are drawn but never on it
    final List<String> front =
        points.stream()
            .filter(row -> row.get("on_front").equals("1"))
            .map(row -> row.get("competitor"))
            .toList();
    assertEquals(List.of("constant-p75", "regression-mean", "regression-p80"), front);
    assertEquals("1", where(points, "competitor", "probabilistic").get("extra"));
    // the constant's curve, over the judged range of promised duration (8 / 12 to 30 / 12, with
    // margins of 0.9 and 1.05): the constant's factor 10 f / 12 within it
    final List<Map<String, String>> curve = csv("study-pooled-front-curve.csv");
    for (final Map<String, String> row : curve) {
      final double duration = Double.parseDouble(row.get("promised_duration_median"));
      assertTrue(
          duration >= 0.9 * 8 / 12 - EPS && duration <= 1.05 * 30 / 12 + EPS, row.toString());
    }
    assertEquals(0.72, Double.parseDouble(curve.get(0).get("factor")), 0.021);
    assertEquals(3.14, Double.parseDouble(curve.get(curve.size() - 1).get("factor")), 0.021);
    final String tex = read("study-pooled-front.tex");
    assertTrue(tex.contains("{study-pooled-front.csv}"));
    assertTrue(tex.contains("{study-pooled-front-curve.csv}"));
    assertTrue(tex.contains("\\label{fig:study-pooled-front}"));
  }

  @Test
  void theOneRunFigureHoldsEachRungsPromisesAndTheRealisedOutcomesOfTheChosenRun()
      throws IOException {
    assertEquals(new StudyRows.RunKey(BENCH, 1), written.figureRun());
    final List<Map<String, String>> rows = csv("study-one-run.csv");
    assertEquals(3 * 4 * 2, rows.size());
    final Map<String, String> p80 =
        rows.stream()
            .filter(r -> r.get("base").equals("regression") && r.get("rung").equals("p80"))
            .findFirst()
            .orElseThrow();
    assertEquals(12.0, Double.parseDouble(p80.get("promised_cost")), EPS);
    assertEquals(16.0, Double.parseDouble(p80.get("promised_duration")), EPS);
    assertEquals(9.0, Double.parseDouble(p80.get("realised_cost")), EPS);
    assertEquals(15.0, Double.parseDouble(p80.get("realised_duration")), EPS);
    assertEquals("1", p80.get("met"));
    final Map<String, String> constant =
        rows.stream()
            .filter(
                r -> r.get("base").equals("constant") && r.get("rung").equals("mean")
                    && r.get("plan").equals("1"))
            .findFirst()
            .orElseThrow();
    assertEquals(18.0, Double.parseDouble(constant.get("realised_duration")), EPS);
    assertEquals("0", constant.get("met"));
    assertTrue(read("study-one-run.tex").contains(BENCH + ", run 1"));
  }

  @Test
  void theOneRunFigureDefaultsToTheFirstRunInWhichEveryBaseSucceeded() {
    final StudyAnalysis.Written byDefault =
        StudyAnalysis.write(new RecordsStore(results), out, Optional.empty());
    assertEquals(new StudyRows.RunKey(BENCH, 0), byDefault.figureRun());
  }
}
