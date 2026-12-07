package spsp.analysis.article;

import static spsp.analysis.article.Portuguese.number;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** The article's tables, in LaTeX, each built from the study's CSVs. */
final class Tables {

  static String competitors(final Csv competitors) {
    final List<List<String>> rows = new ArrayList<>();
    for (final Csv.Row row : competitors.rows()) {
      final String name = row.text("competitor");
      if (Portuguese.FOLDED.equals(name) || !Portuguese.inArticle(name)) {
        continue; // analogy-p80 is identical to analogy-p75 (same factor)
      }
      String shown = Portuguese.rowLabel(name);
      if (Portuguese.EXTRAS.containsKey(name)) {
        shown = "\\textit{" + shown + "}";
      }
      rows.add(
          List.of(
              shown,
              number(row.number("factor"), 3),
              number(row.number("met"), 2),
              number(row.number("promised_duration_median"), 2),
              number(row.number("realised_over_promised_duration"), 2),
              number(row.number("promise_against_ceiling_median"), 2)));
    }
    final String caption =
        "Concorrentes nas "
            + count(competitors, "runs")
            + " execuções. Cumpr.: fração média de planos cuja promessa foi"
            + " cumprida (duração e custo realizados $\\le$ prometidos). Prazo prom.: mediana da"
            + " duração prometida $\\div$ a menor duração realizada da execução. Real/prom.:"
            + " mediana de duração realizada $\\div$ prometida. Prom./teto: mediana da duração"
            + " prometida $\\div$ a menor duração do oráculo. Em itálico, a abordagem"
            + " extra.";
    return table(
        rows,
        List.of("Concorrente", "Fator", "Cumpr.", "Prazo prom.", "Real/prom.", "Prom./teto"),
        "lrrrrr",
        caption,
        "tab:concorrentes");
  }

  /**
   * The ladder's competitors (the gap summary's rows) against the matched constant. The gap is the
   * mean over the instances of each instance's mean gap over its runs, skipping missing ones.
   */
  static String gap(final Csv gaps, final Csv summary, final Csv tests) {
    final Map<String, Csv.Row> gapByName = byCompetitor(gaps);
    final Map<String, double[]> sums = new HashMap<>(); // competitor -> {sum, count}
    for (final Csv.Row row : tests.rows()) {
      final double gap = row.number("mean_gap");
      final double[] sum = sums.computeIfAbsent(row.text("competitor"), name -> new double[2]);
      if (!Double.isNaN(gap)) {
        sum[0] += gap;
        sum[1]++;
      }
    }
    final List<List<String>> rows = new ArrayList<>();
    for (final Csv.Row row : summary.rows()) {
      final String name = row.text("competitor");
      if (Portuguese.FOLDED.equals(name)) {
        continue;
      }
      final Csv.Row gap = gapByName.get(name);
      final double[] sum = sums.get(name);
      if (gap == null || sum == null) {
        throw new IllegalArgumentException(
            name + " is in the gap summary but not in the "
                + (gap == null ? "gap table" : "gap tests"));
      }
      final double meanGap = sum[1] == 0 ? Double.NaN : sum[0] / sum[1];
      rows.add(
          List.of(
              Portuguese.rowLabel(name),
              number(gap.number("matched_factor_median"), 2),
              Double.isNaN(meanGap) ? Portuguese.MISSING : number(meanGap, 3).replace("-", "$-$"),
              Portuguese.count(row.number("better")),
              Portuguese.count(row.number("same")),
              Portuguese.count(row.number("worse")),
              Portuguese.count(row.number("too few runs"))));
    }
    final String caption =
        "Cada concorrente contra a constante casada, isto é, a constante com fator escalado para"
            + " prometer a mesma duração mediana na mesma execução. Fator casado: mediana do fator"
            + " da constante. Gap: média, nas "
            + count(gaps, "runs")
            + " execuções, da fração cumprida do concorrente"
            + " menos a da constante casada. Colunas finais: instâncias (de "
            + count(summary, "benchmarks")
            + ") em que o"
            + " concorrente cumpriu mais, igual ou menos (Wilcoxon de um grupo, Holm, $\\alpha ="
            + " 0{,}05$), ou sem teste por terem menos de 6 execuções com gap diferente de zero.";
    return table(
        rows,
        List.of("Concorrente", "Fator casado", "Gap", "Melhor", "Igual", "Pior", "Sem teste"),
        "lrrrrrr",
        caption,
        "tab:gap");
  }

  /** The shares of promises met that the price table reads off the constant's curve. */
  private static final double[] PRICE_LEVELS = {0.5, 0.7, 0.8, 0.9, 0.95};

  /**
   * The price of reliability: for each share, the first point of the constant's curve (in its
   * order, the factor's) that meets at least that share.
   */
  static String price(final Csv curve) {
    final List<List<String>> rows = new ArrayList<>();
    for (final double level : PRICE_LEVELS) {
      final Csv.Row point =
          curve.rows().stream()
              .filter(row -> row.number("met") >= level)
              .findFirst()
              .orElseThrow(
                  () ->
                      new IllegalArgumentException(
                          "the constant's curve never meets " + level + " of its promises"));
      rows.add(
          List.of(
              Portuguese.percent(level),
              number(point.number("factor"), 2),
              number(point.number("promised_duration_median"), 2),
              number(point.number("promised_cost_median"), 2)));
    }
    final String caption =
        "Preço da confiabilidade: para cada fração de promessas cumpridas desejada, o menor fator"
            + " da constante (sobre a estimativa de 5 dias por tarefa) que a atinge, e as"
            + " promessas medianas de duração e custo resultantes, como múltiplos da menor"
            + " duração e do menor custo realizados na execução. Lidos da curva exata da"
            + " constante (fatores de 0{,}5 a 4{,}5, passo 0{,}02), "
            + count(curve, "runs")
            + " execuções.";
    return table(
        rows,
        List.of("Cumprir", "Fator", "Prazo prom.", "Custo prom."),
        "rrrr",
        caption,
        "tab:preco");
  }

  /** Each base's regret against the oracle: median [P25; P75] of duration and cost. */
  static String regret(final Csv regret) {
    final List<List<String>> rows = new ArrayList<>();
    for (final Csv.Row row : regret.rows()) {
      rows.add(
          List.of(
              Portuguese.base(row.text("base")),
              spread(row, "duration"),
              spread(row, "cost"),
              Portuguese.count(row.number("beats_duration"))
                  + " / "
                  + Portuguese.count(row.number("beats_cost"))));
    }
    final String caption =
        "Perda do cronograma contra o oráculo, que planeja já conhecendo as durações reais."
            + " Prazo: menor duração realizada da base $\\div$ menor duração do oráculo; Custo: o"
            + " mesmo para o custo. Mediana [P25; P75] em "
            + count(regret, "runs")
            + " execuções. Supera: execuções em que"
            + " a base ficou abaixo do oráculo (prazo / custo), possíveis porque o NSGA-II é"
            + " heurístico.";
    return table(
        rows, List.of("Base", "Prazo", "Custo", "Supera"), "lccc", caption, "tab:oraculo");
  }

  private static String spread(final Csv.Row row, final String measure) {
    return number(row.number(measure + "_median"), 2)
        + " ["
        + number(row.number(measure + "_p25"), 2)
        + "; "
        + number(row.number(measure + "_p75"), 2)
        + "]";
  }

  /**
   * The one count (of runs or benchmark instances) a CSV's rows share in {@code column}, for a
   * caption; rows that leave it empty are skipped.
   *
   * @throws IllegalArgumentException when the rows give no count or different ones
   */
  private static String count(final Csv csv, final String column) {
    final Set<Double> counts =
        csv.rows().stream()
            .map(row -> row.number(column))
            .filter(value -> !Double.isNaN(value))
            .collect(Collectors.toCollection(TreeSet::new));
    if (counts.size() != 1) {
      throw new IllegalArgumentException(
          csv.file() + ": the rows should share one count of " + column + ", not " + counts);
    }
    return Portuguese.count(counts.iterator().next());
  }

  private static Map<String, Csv.Row> byCompetitor(final Csv csv) {
    final Map<String, Csv.Row> rows = new HashMap<>();
    csv.rows().forEach(row -> rows.putIfAbsent(row.text("competitor"), row));
    return rows;
  }

  /** A {@code table} float holding a {@code tabular} with horizontal rules, as in the article. */
  static String table(
      final List<List<String>> rows,
      final List<String> header,
      final String spec,
      final String caption,
      final String tag) {
    final String body =
        rows.stream()
            .map(row -> String.join(" & ", row) + " \\\\")
            .collect(Collectors.joining("\n"));
    return "\\begin{table}[ht]\n\\centering\n\\caption{"
        + caption
        + "}\\label{"
        + tag
        + "}\n\\small\n\\begin{tabular}{"
        + spec
        + "}\n\\hline\n"
        + String.join(" & ", header)
        + " \\\\\n\\hline\n"
        + body
        + "\n\\hline\n\\end{tabular}\n\\end{table}\n";
  }

  private Tables() {}
}
