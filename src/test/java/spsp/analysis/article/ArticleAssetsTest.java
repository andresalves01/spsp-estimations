package spsp.analysis.article;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The article's assets from small hand-made CSVs with today's columns and the new names. The
 * expected LaTeX is worked by hand, rounding the exact binary value half to even as Python's format
 * does.
 */
class ArticleAssetsTest {

  @TempDir Path results;
  @TempDir Path out;

  private static final String COMPETITORS_HEADER =
      "competitor,label,extra,base,rung,factor,benchmarks,runs,failed,on_front,met,"
          + "promised_duration_median,promised_duration_p25,promised_duration_p75,"
          + "promised_cost_median,promised_cost_p25,promised_cost_p75,"
          + "realised_over_promised_duration,with_oracle,promise_against_ceiling_median,"
          + "promise_against_ceiling_p25,promise_against_ceiling_p75";

  private static final String GAP_HEADER =
      "competitor,label,extra,base,rung,benchmarks,runs,with_gap,matched_factor_median,"
          + "matched_factor_p25,matched_factor_p75,gap_median,gap_p25,gap_p75,cost_gap_median,"
          + "cost_gap_p25,cost_gap_p75";

  private static final String GAP_SUMMARY_HEADER =
      "competitor,label,benchmarks,with_gap,better,same,worse,too few runs";

  private static final String GAP_TESTS_HEADER =
      "benchmark,T,E,competitor,label,with_gap,differing,without_gap,mean_gap,median_gap,above,"
          + "below,statistic,p,p_holm,outcome";

  private static final String CURVE_HEADER =
      "factor,runs,met,promised_duration_median,promised_cost_median";

  private static final String TYPICAL_RUN_HEADER =
      "benchmark,run,source_project,factor,series,cost,duration";

  private static final String REGRET_HEADER =
      "base,label,benchmarks,runs,without_oracle,duration_median,duration_p25,duration_p75,"
          + "cost_median,cost_p25,cost_p75,hypervolume_median,hypervolume_p25,hypervolume_p75,"
          + "beats_duration,beats_cost,beats_hypervolume";

  /** A CSV with a header of today's columns; cells not given are left empty. */
  private static final class Fixture {
    private final List<String> columns;
    private final List<Map<String, String>> rows = new ArrayList<>();

    Fixture(final String header) {
      columns = List.of(header.split(","));
    }

    Fixture row(final String... cells) {
      final Map<String, String> row = new LinkedHashMap<>();
      for (int i = 0; i < cells.length; i += 2) {
        if (!columns.contains(cells[i])) {
          throw new IllegalArgumentException("no column " + cells[i]);
        }
        row.put(cells[i], cells[i + 1]);
      }
      rows.add(row);
      return this;
    }

    /** Sets {@code column} to {@code value} in every row that does not give it. */
    Fixture everyRow(final String column, final String value) {
      if (!columns.contains(column)) {
        throw new IllegalArgumentException("no column " + column);
      }
      rows.forEach(row -> row.putIfAbsent(column, value));
      return this;
    }

    void writeTo(final Path file) throws IOException {
      final StringBuilder text = new StringBuilder(String.join(",", columns)).append('\n');
      for (final Map<String, String> row : rows) {
        text.append(
                String.join(
                    ",", columns.stream().map(c -> row.getOrDefault(c, "")).toList()))
            .append('\n');
      }
      Files.writeString(file, text, StandardCharsets.UTF_8);
    }
  }

  @BeforeEach
  void studyCsvs() throws IOException {
    writeStudyCsvs("540", "18");
  }

  /** The study's CSVs, every row of them over {@code runs} runs of {@code benchmarks} instances. */
  private void writeStudyCsvs(final String runs, final String benchmarks) throws IOException {
    new Fixture(COMPETITORS_HEADER)
        .row(
            "competitor", "constant-mean", "label", "Constant · mean", "extra", "False",
            "base", "constant", "rung", "mean", "factor", "1.2516499282639886",
            "met", "0.5308317866239426", "promised_duration_median", "1.3124931709368222",
            "realised_over_promised_duration", "0.9637863887329994",
            "promise_against_ceiling_median", "1.3876468644080586")
        // 0.125 and 2.675 sit on (or, in binary, just below) a half: Python prints 0.12, 2.67.
        .row(
            "competitor", "analogy-p75", "extra", "False", "factor", "2.0", "met", "0.125",
            "promised_duration_median", "2.675", "realised_over_promised_duration", "0.5",
            "promise_against_ceiling_median", "2.538951690047062")
        .row(
            "competitor", "analogy-p80", "extra", "False", "factor", "2.0", "met", "0.125",
            "promised_duration_median", "2.675", "realised_over_promised_duration", "0.5",
            "promise_against_ceiling_median", "2.538951690047062")
        // No oracle for this one: its promise against the ceiling is missing.
        .row(
            "competitor", "regression-p90", "extra", "False", "factor", "2.7435095157112825",
            "met", "0.9678202701462165", "promised_duration_median", "2.6398346861072657",
            "realised_over_promised_duration", "0.4756295007084075")
        .row(
            "competitor", "regression-uncalibrated", "extra", "True", "factor", "1.0",
            "met", "0.20263640762913304", "promised_duration_median", "0.9622108729675254",
            "realised_over_promised_duration", "1.304894061146522",
            "promise_against_ceiling_median", "1.0242221356194992")
        .row(
            "competitor", "probabilistic", "label", "\"Probabilistic, P90 of scenarios (extra)\"",
            "extra", "True", "met", "0.766653532607572",
            "promised_duration_median", "1.582048420504373",
            "realised_over_promised_duration", "0.7294513955087147",
            "promise_against_ceiling_median", "1.6736741954333643")
        .everyRow("runs", runs)
        .everyRow("benchmarks", benchmarks)
        .writeTo(results.resolve("study-competitors.csv"));

    final Fixture gaps = new Fixture(GAP_HEADER);
    for (final String[] row :
        new String[][] {
          {"analogy-mean", "1.3082803385374546"},
          {"analogy-p75", "2.2680458321917083"},
          {"analogy-p80", "2.2680458321917083"},
          {"regression-p80", "1.7079772556614174"},
          {"regression-p90", "2.4643102533615"},
          {"regression-uncalibrated", "0.898232807012008"},
        }) {
      gaps.row("competitor", row[0], "matched_factor_median", row[1]);
    }
    gaps.everyRow("runs", runs).everyRow("benchmarks", benchmarks);
    gaps.writeTo(results.resolve("study-gap.csv"));

    final Fixture summary = new Fixture(GAP_SUMMARY_HEADER);
    for (final String[] row :
        new String[][] {
          {"analogy-mean", "0", "13", "3", "2"},
          {"analogy-p75", "0", "2", "0", "16"},
          {"analogy-p80", "0", "2", "0", "16"},
          {"regression-p80", "1", "7", "0", "10"},
          {"regression-p90", "0", "1", "0", "17"},
        }) {
      summary.row(
          "competitor", row[0], "better", row[1], "same", row[2], "worse", row[3],
          "too few runs", row[4]);
    }
    summary.everyRow("benchmarks", benchmarks);
    summary.writeTo(results.resolve("study-gap-summary.csv"));

    // The mean gap is the mean over the instances' rows, skipping the missing ones.
    final Fixture tests = new Fixture(GAP_TESTS_HEADER);
    for (final String[] row :
        new String[][] {
          {"inst10-5-10-5", "analogy-mean", "-0.1"},
          {"inst20-5-10-5", "analogy-mean", "-0.04"},
          {"inst10-5-10-5", "analogy-p75", "0.02"},
          {"inst20-5-10-5", "analogy-p75", ""},
          {"inst10-5-10-5", "analogy-p80", "0.02"},
          {"inst20-5-10-5", "analogy-p80", ""},
          {"inst10-5-10-5", "regression-p80", "-0.0002"},
          {"inst20-5-10-5", "regression-p80", "0.0001"},
          {"inst10-5-10-5", "regression-p90", ""},
          {"inst20-5-10-5", "regression-p90", ""},
        }) {
      tests.row("benchmark", row[0], "competitor", row[1], "mean_gap", row[2]);
    }
    tests.writeTo(results.resolve("study-gap-tests.csv"));

    // The constant's exact curve, in factor order.
    final Fixture curve = new Fixture(CURVE_HEADER);
    for (final String[] row :
        new String[][] {
          {"0.5", "0.003", "0.5243", "0.4766"},
          {"1.0", "0.4", "1.0712", "0.9734"},
          {"1.2", "0.5", "1.2834", "1.1612"},
          {"1.5", "0.75", "1.5512", "1.4123"},
          {"1.7", "0.85", "1.7631", "1.6049"},
          {"2.0", "0.96", "2.0612", "1.8734"},
          {"2.5", "0.99", "2.6047", "2.3713"},
          {"3.0", "0.999", "3.1253", "2.8456"},
        }) {
      curve.row(
          "factor", row[0], "runs", runs, "met", row[1], "promised_duration_median", row[2],
          "promised_cost_median", row[3]);
    }
    curve.writeTo(results.resolve("study-constant-curve.csv"));

    // The analogy has no oracle to compare with: every number of its row is missing.
    new Fixture(REGRET_HEADER)
        .row(
            "base", "constant", "label", "Constant", "duration_median", "1.0766084292023113",
            "duration_p25", "1.03991645237857", "duration_p75", "1.1309314464261089",
            "cost_median", "1.0191091692552927", "cost_p25", "1.009205672075659",
            "cost_p75", "1.0315466129850277", "beats_duration", "1", "beats_cost", "28")
        .row("base", "analogy", "label", "Analogy", "without_oracle", "30")
        .row(
            "base", "regression", "label", "Regression", "duration_median", "1.0800179126087852",
            "duration_p25", "1.0370269421419358", "duration_p75", "1.1364131231358123",
            "cost_median", "1.0174446091871894", "cost_p25", "1.0089280404657572",
            "cost_p75", "1.0313711090395392", "beats_duration", "2", "beats_cost", "36")
        .everyRow("runs", runs)
        .everyRow("benchmarks", benchmarks)
        .writeTo(results.resolve("study-regret.csv"));
    // Out of order, to be sorted by cost; 1234567.89 and 12.345678 round to 1234.568 and 12.3457.
    final Fixture typical = new Fixture(TYPICAL_RUN_HEADER);
    for (final String[] row :
        new String[][] {
          {"promised", "1234567.89", "12.345678"},
          {"promised", "1100000.0", "15.0"},
          {"realised", "1000000.0", "10.0"},
          {"oracle", "800000.0", "8.0"},
        }) {
      typical.row("series", row[0], "cost", row[1], "duration", row[2]);
    }
    typical
        .everyRow("benchmark", "inst20-10-10-5")
        .everyRow("run", "3")
        .everyRow("source_project", "jena")
        .everyRow("factor", "1.2516499282639886")
        .writeTo(results.resolve("study-typical-run.csv"));
  }

  private String generated(final String name) throws IOException {
    ArticleAssets.write(results, out);
    return Files.readString(out.resolve(name), StandardCharsets.UTF_8);
  }

  @Test
  void competitorsTableInPortugueseWithAnalogysP80FoldedIntoP75AndTheExtraInItalics()
      throws IOException {
    assertEquals(
        """
        \\begin{table}[ht]
        \\centering
        \\caption{Concorrentes nas 540 execuções. Cumpr.: fração média de planos cuja promessa \
        foi cumprida (duração e custo realizados $\\le$ prometidos). Prazo prom.: mediana da \
        duração prometida $\\div$ a menor duração realizada da execução. Real/prom.: mediana de \
        duração realizada $\\div$ prometida. Prom./teto: mediana da duração prometida $\\div$ a \
        menor duração do oráculo. Em itálico, a abordagem extra.}\
        \\label{tab:concorrentes}
        \\small
        \\begin{tabular}{lrrrrr}
        \\hline
        Concorrente & Fator & Cumpr. & Prazo prom. & Real/prom. & Prom./teto \\\\
        \\hline
        Constante · média & 1{,}252 & 0{,}53 & 1{,}31 & 0{,}96 & 1{,}39 \\\\
        Analogia · P75 = P80 & 2{,}000 & 0{,}12 & 2{,}67 & 0{,}50 & 2{,}54 \\\\
        Regressão · P90 & 2{,}744 & 0{,}97 & 2{,}64 & 0{,}48 & -- \\\\
        \\textit{Regressão sem calibrar} & 1{,}000 & 0{,}20 & 0{,}96 & 1{,}30 & 1{,}02 \\\\
        \\hline
        \\end{tabular}
        \\end{table}
        """,
        generated("concorrentes.tex"));
  }

  @Test
  void gapTableHasTheLaddersCompetitorsWithAMinusSignAndDashesForAMissingGap()
      throws IOException {
    assertEquals(
        """
        \\begin{table}[ht]
        \\centering
        \\caption{Cada concorrente contra a constante casada, isto é, a constante com fator \
        escalado para prometer a mesma duração mediana na mesma execução. Fator casado: mediana \
        do fator da constante. Gap: média, nas 540 execuções, da fração cumprida do concorrente \
        menos a da constante casada. Colunas finais: instâncias (de 18) em que o concorrente \
        cumpriu mais, igual ou menos (Wilcoxon de um grupo, Holm, $\\alpha = 0{,}05$), ou sem \
        teste por terem menos de 6 execuções com gap diferente de zero.}\\label{tab:gap}
        \\small
        \\begin{tabular}{lrrrrrr}
        \\hline
        Concorrente & Fator casado & Gap & Melhor & Igual & Pior & Sem teste \\\\
        \\hline
        Analogia · média & 1{,}31 & $-$0{,}070 & 0 & 13 & 3 & 2 \\\\
        Analogia · P75 = P80 & 2{,}27 & 0{,}020 & 0 & 2 & 0 & 16 \\\\
        Regressão · P80 & 1{,}71 & $-$0{,}000 & 1 & 7 & 0 & 10 \\\\
        Regressão · P90 & 2{,}46 & -- & 0 & 1 & 0 & 17 \\\\
        \\hline
        \\end{tabular}
        \\end{table}
        """,
        generated("gap.tex"));
  }

  @Test
  void priceTableReadsTheSmallestFactorThatMeetsEachShareOffTheConstantsCurve()
      throws IOException {
    assertEquals(
        """
        \\begin{table}[ht]
        \\centering
        \\caption{Preço da confiabilidade: para cada fração de promessas cumpridas desejada, o \
        menor fator da constante (sobre a estimativa de 5 dias por tarefa) que a atinge, e as \
        promessas medianas de duração e custo resultantes, como múltiplos da menor duração e do \
        menor custo realizados na execução. Lidos da curva exata da constante (fatores de 0{,}5 \
        a 4{,}5, passo 0{,}02), 540 execuções.}\\label{tab:preco}
        \\small
        \\begin{tabular}{rrrr}
        \\hline
        Cumprir & Fator & Prazo prom. & Custo prom. \\\\
        \\hline
        50\\% & 1{,}20 & 1{,}28 & 1{,}16 \\\\
        70\\% & 1{,}50 & 1{,}55 & 1{,}41 \\\\
        80\\% & 1{,}70 & 1{,}76 & 1{,}60 \\\\
        90\\% & 2{,}00 & 2{,}06 & 1{,}87 \\\\
        95\\% & 2{,}00 & 2{,}06 & 1{,}87 \\\\
        \\hline
        \\end{tabular}
        \\end{table}
        """,
        generated("preco.tex"));
  }

  @Test
  void regretTableGivesEachBasesMedianAndQuartilesAgainstTheOracle() throws IOException {
    assertEquals(
        """
        \\begin{table}[ht]
        \\centering
        \\caption{Perda do cronograma contra o oráculo, que planeja já conhecendo as durações \
        reais. Prazo: menor duração realizada da base $\\div$ menor duração do oráculo; Custo: o \
        mesmo para o custo. Mediana [P25; P75] em 540 execuções. Supera: execuções em que a base \
        ficou abaixo do oráculo (prazo / custo), possíveis porque o NSGA-II é heurístico.}\
        \\label{tab:oraculo}
        \\small
        \\begin{tabular}{lccc}
        \\hline
        Base & Prazo & Custo & Supera \\\\
        \\hline
        Constante & 1{,}08 [1{,}04; 1{,}13] & 1{,}02 [1{,}01; 1{,}03] & 1 / 28 \\\\
        Analogia & -- [--; --] & -- [--; --] & -- / -- \\\\
        Regressão & 1{,}08 [1{,}04; 1{,}14] & 1{,}02 [1{,}01; 1{,}03] & 2 / 36 \\\\
        \\hline
        \\end{tabular}
        \\end{table}
        """,
        generated("oraculo.tex"));
  }

  @Test
  void theCaptionsCountTheRunsAndInstancesTheCsvsWereMadeFrom() throws IOException {
    writeStudyCsvs("60", "2");
    ArticleAssets.write(results, out);

    assertTrue(read("concorrentes.tex").contains("{Concorrentes nas 60 execuções."));
    assertTrue(read("gap.tex").contains("Gap: média, nas 60 execuções, da fração"));
    assertTrue(read("gap.tex").contains("Colunas finais: instâncias (de 2) em que"));
    assertTrue(read("preco.tex").contains("passo 0{,}02), 60 execuções.}"));
    assertTrue(read("oraculo.tex").contains("Mediana [P25; P75] em 60 execuções."));
    for (final String table : List.of("concorrentes", "gap", "preco", "oraculo")) {
      assertFalse(read(table + ".tex").contains("540"), table);
      assertFalse(read(table + ".tex").contains("de 18"), table);
    }
  }

  @Test
  void aCsvWhoseRowsCountDifferentRunsIsRefused() throws IOException {
    new Fixture(CURVE_HEADER)
        .row("factor", "1.0", "runs", "540", "met", "0.5")
        .row("factor", "2.0", "runs", "510", "met", "0.96")
        .writeTo(results.resolve("study-constant-curve.csv"));

    final IllegalArgumentException refused =
        assertThrows(IllegalArgumentException.class, () -> ArticleAssets.write(results, out));
    assertTrue(refused.getMessage().contains("runs"), refused.getMessage());
  }

  private String read(final String name) throws IOException {
    return Files.readString(out.resolve(name), StandardCharsets.UTF_8);
  }

  @Test
  void writesThePythonsTablesFromTheStudysCsvs() throws IOException, URISyntaxException {
    final Path resources =
        Path.of(ArticleAssetsTest.class.getResource("/article-assets/README.md").toURI())
            .getParent();
    ArticleAssets.write(resources.resolve("study"), out);
    for (final String table : List.of("concorrentes", "gap", "preco", "oraculo")) {
      assertEquals(
          Files.readString(resources.resolve("python/" + table + ".tex"), StandardCharsets.UTF_8),
          Files.readString(out.resolve(table + ".tex"), StandardCharsets.UTF_8),
          table);
    }
  }

  @Test
  void frontsFigureWritesEachSeriesSortedByCostInThousandsAndDrawsThemWithPgfplots()
      throws IOException {
    assertEquals(
        "custo,duracao\n1100.000,15.0000\n1234.568,12.3457\n",
        generated("fronteira-prometida.csv"));
    assertEquals("custo,duracao\n1000.000,10.0000\n", generated("fronteira-realizada.csv"));
    assertEquals("custo,duracao\n800.000,8.0000\n", generated("fronteira-oraculo.csv"));
    final String figure = generated("fronteira.tex");
    assertTrue(figure.contains("(inst20-10-10-5, run 3, source project jena)"), figure);
    // Costs from 800 to 1234.568 thousand: 434.6 in at most 4 steps of 1, 2 or 5 x 10^k is 200.
    assertTrue(figure.contains("xtick distance=200,"), figure);
    for (final String csv :
        List.of("fronteira-prometida.csv", "fronteira-realizada.csv", "fronteira-oraculo.csv")) {
      assertTrue(
          figure.contains("{\\fronteiradir/" + csv + "}"), csv + " not drawn:\n" + figure);
    }
    for (final String entry :
        List.of(
            "Constante no nível da média: promessa", "Os mesmos planos, realizados", "Oráculo")) {
      assertTrue(
          figure.contains("\\addlegendentry{" + entry + "}"), entry + " missing:\n" + figure);
    }
  }

  @Test
  void theFrontsFiguresCostTicksAreARoundDistanceThatGivesAtMostFourSteps() {
    assertEquals("50", FrontsFigure.tickDistance(152.1));
    assertEquals("100", FrontsFigure.tickDistance(399));
    assertEquals("0.5", FrontsFigure.tickDistance(1.5));
    assertEquals("1", FrontsFigure.tickDistance(4));
  }

  @Test
  void curveFigureDataIsTheConstantsCurveAroundTheCompetitorsAndTheirPoints()
      throws IOException {
    // The competitors promise between 0.962 and 2.675: the curve is kept from 0.9 times the
    // smallest promise to 1.05 times the largest.
    assertEquals(
        """
        factor,promised_duration_median,met
        1.0,1.0712,0.4
        1.2,1.2834,0.5
        1.5,1.5512,0.75
        1.7,1.7631,0.85
        2.0,2.0612,0.96
        2.5,2.6047,0.99
        """,
        generated("curva-constante.csv"));
    assertEquals(
        """
        competitor,promised_duration_median,met
        constant-mean,1.3124931709368222,0.5308317866239426
        analogy-p75,2.675,0.125
        analogy-p80,2.675,0.125
        regression-p90,2.6398346861072657,0.9678202701462165
        regression-uncalibrated,0.9622108729675254,0.20263640762913304
        """,
        generated("curva-pontos.csv"));
  }

  @Test
  void curveFigureIsDrawnByPgfplotsFromItsCsvsWithEveryCompetitorStyledAndTheLegendInPortuguese()
      throws IOException {
    final String figure = generated("curva.tex");
    assertTrue(figure.contains("\\begin{tikzpicture}"), figure);
    assertTrue(figure.contains("{\\curvadir/curva-constante.csv}"), figure);
    assertTrue(figure.contains("{\\curvadir/curva-pontos.csv}"), figure);
    for (final String competitor :
        List.of(
            "constant-mean", "constant-p75", "constant-p80", "constant-p90",
            "analogy-mean", "analogy-p75", "analogy-p80", "analogy-p90",
            "regression-mean", "regression-p75", "regression-p80", "regression-p90",
            "regression-uncalibrated")) {
      assertTrue(figure.contains(competitor + "={"), competitor + " has no style:\n" + figure);
    }
    for (final String entry :
        List.of(
            "Constante, qualquer fator", "Constante", "Analogia", "Regressão", "Média", "P75",
            "P80", "P90", "Regressão sem calibrar")) {
      assertTrue(
          figure.contains("\\addlegendentry{" + entry + "}"), entry + " missing:\n" + figure);
    }
    assertFalse(figure.contains("probabilistic"), figure);
    assertFalse(figure.contains("Probabilística"), figure);
    assertTrue(
        figure.contains("xlabel={Duração prometida (mediana, $\\times$ menor duração realizada)}"),
        figure);
    assertTrue(figure.contains("ylabel={Fração de promessas cumpridas}"), figure);
  }
}
