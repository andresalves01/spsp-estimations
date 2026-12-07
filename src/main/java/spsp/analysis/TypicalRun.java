package spsp.analysis;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import spsp.planning.ApproachNames;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;
import spsp.study.StudyJudging;
import spsp.study.StudySummary;

/**
 * The run the article draws: the fronts of one run, chosen by a rule rather than by eye, so the
 * figure shows what the study's runs usually look like.
 *
 * <p>The benchmark instance is the first with T = 20 tasks in name order (the middle size), else
 * the first. Of its runs, the one drawn is the run in which the constant at the mean rung is most
 * typical: its median over plans of realised / promised duration is the closest to the median of
 * that value over the instance's runs. With an even number of runs the two middle ones are equally
 * close, and the tie goes to the lower run.
 *
 * <p>The CSV ({@link #FILE}) holds that run's (cost, duration) points in three series: {@code
 * promised}, the constant's promises at the mean rung; {@code realised}, the same plans with the
 * observed durations; and {@code oracle}, the oracle's front.
 */
final class TypicalRun {

  static final String FILE = "study-typical-run.csv";

  static final List<String> COLUMNS =
      List.of("benchmark", "run", "source_project", "factor", "series", "cost", "duration");

  private static final String BASE = ApproachNames.CONSTANT;

  private static final String RUNG = "mean";

  /** Distances closer than this are a tie, so rounding cannot split the two middle runs. */
  private static final double TIE = 1e-9;

  private TypicalRun() {}

  /** The run to draw; empty when no run of the instance has an ok constant. */
  static Optional<StudyRows.RunKey> choose(final StudyRows rows) {
    final List<String> benchmarks =
        rows.competitors().stream()
            .map(StudyRows.CompetitorRow::benchmark)
            .distinct()
            .sorted()
            .toList();
    if (benchmarks.isEmpty()) {
      return Optional.empty();
    }
    final String benchmark =
        benchmarks.stream()
            .filter(name -> StudyRows.benchmarkSize(name)[0] == 20)
            .findFirst()
            .orElse(benchmarks.get(0));
    final String competitor = StudySummary.competitorName(BASE, RUNG);
    final Map<Integer, Double> ratios = new LinkedHashMap<>();
    rows.competitors().stream()
        .filter(
            row ->
                row.benchmark().equals(benchmark)
                    && row.competitor().equals(competitor)
                    && row.isOk()
                    && !Double.isNaN(row.realisedOverPromisedDuration()))
        .sorted((a, b) -> Integer.compare(a.run(), b.run()))
        .forEach(row -> ratios.put(row.run(), row.realisedOverPromisedDuration()));
    if (ratios.isEmpty()) {
      return Optional.empty();
    }
    final double centre =
        Statistics.median(ratios.values().stream().mapToDouble(Double::doubleValue).toArray());
    int chosen = -1;
    double closest = Double.POSITIVE_INFINITY;
    for (final Map.Entry<Integer, Double> entry : ratios.entrySet()) {
      final double distance = Math.abs(entry.getValue() - centre);
      if (distance < closest - TIE) {
        chosen = entry.getKey();
        closest = distance;
      }
    }
    return Optional.of(new StudyRows.RunKey(benchmark, chosen));
  }

  /** The chosen run's three series; the oracle's is missing when it has no ok record. */
  static Table fronts(
      final RecordsStore store, final StudyRows rows, final StudyRows.RunKey key) {
    final Map<String, RunRecord> records = store.readRun(store.runDir(key.benchmark(), key.run()));
    final RunRecord constant = records.get(StudySummary.BASES.get(BASE));
    final double factor = rows.summaries().get(key).factors().get(BASE).get(RUNG);
    final Map<String, double[][]> series = new LinkedHashMap<>();
    series.put("promised", StudyJudging.promises(constant, factor));
    series.put("realised", constant.front().realised());
    final RunRecord oracle = records.get(ApproachNames.ORACLE);
    if (oracle != null && oracle.isOk()) {
      series.put("oracle", oracle.front().realised());
    }
    final Table table = new Table(COLUMNS);
    for (final Map.Entry<String, double[][]> entry : series.entrySet()) {
      for (final double[] point : entry.getValue()) {
        final Map<String, Object> cells = new LinkedHashMap<>();
        cells.put("benchmark", key.benchmark());
        cells.put("run", key.run());
        cells.put("source_project", constant.instance().sourceProject());
        cells.put("factor", factor);
        cells.put("series", entry.getKey());
        cells.put("cost", point[0]);
        cells.put("duration", point[1]);
        table.add(cells);
      }
    }
    return table;
  }

  /** The table {@link #FILE} holds: the chosen run's fronts, or only the header without one. */
  static Table table(final RecordsStore store, final StudyRows rows) {
    return choose(rows).map(key -> fronts(store, rows, key)).orElseGet(() -> new Table(COLUMNS));
  }
}
