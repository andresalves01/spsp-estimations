package spsp.analysis;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;
import spsp.study.StudyJudging;
import spsp.study.StudySummary;

/**
 * Hand-made runs for the table tests: one run's records with hand-picked fronts, and its study
 * summary judged from them ({@code StudyJudging.summarise}) with hand-picked factors, so the
 * expected values are worked out by hand.
 */
final class StudyFixture {

  static final String BENCH = "inst10-5-10-5";

  /** The same hand-picked ladder for every base, so a competitor's promise is easy to work out. */
  static final Map<String, Map<String, Double>> FACTORS = ladder();

  /** A front of a stored record: P promised and P realised (cost, duration). */
  record Plans(double[][] promises, double[][] realised) {}

  /** A failed record (no feasible plan). */
  static final Plans FAILED = new Plans(new double[0][], new double[0][]);

  private StudyFixture() {}

  private static Map<String, Map<String, Double>> ladder() {
    final Map<String, Map<String, Double>> factors = new LinkedHashMap<>();
    for (final String base : StudySummary.BASES.keySet()) {
      final Map<String, Double> rungs = new LinkedHashMap<>();
      rungs.put("mean", 1.0);
      rungs.put("p75", 1.5);
      rungs.put("p80", 2.0);
      rungs.put("p90", 3.0);
      factors.put(base, rungs);
    }
    return factors;
  }

  static Plans front(final double[][] promises, final double[][] realised) {
    return new Plans(promises, realised);
  }

  /** {@code plans} plans whose (cost, duration) all equal {@code value}. */
  static double[][] same(final double value, final int plans) {
    final double[][] front = new double[plans][];
    for (int p = 0; p < plans; p++) {
      front[p] = new double[] {value, value};
    }
    return front;
  }

  static double[][] same(final double value) {
    return same(value, 1);
  }

  static double[][] points(final double... costsAndDurations) {
    final double[][] front = new double[costsAndDurations.length / 2][];
    for (int p = 0; p < front.length; p++) {
      front[p] = new double[] {costsAndDurations[2 * p], costsAndDurations[2 * p + 1]};
    }
    return front;
  }

  /** Every base promising {@code promises} and realising {@code realised} on one plan. */
  static Map<String, Plans> everyBase(final double promises, final double realised) {
    final Map<String, Plans> fronts = new LinkedHashMap<>();
    for (final String approach : StudySummary.BASES.values()) {
      fronts.put(approach, front(same(promises), same(realised)));
    }
    return fronts;
  }

  static Map<String, Plans> everyBase() {
    return everyBase(10, 5);
  }

  static Map<String, Plans> with(final Map<String, Plans> fronts, final Object... more) {
    final Map<String, Plans> all = new LinkedHashMap<>(fronts);
    for (int i = 0; i < more.length; i += 2) {
      all.put((String) more[i], (Plans) more[i + 1]);
    }
    return all;
  }

  /**
   * Stores one run's records and its study summary. The base approaches promise their plan
   * values; any other one promises a P90.
   */
  static void writeRun(
      final RecordsStore store,
      final String benchmark,
      final int run,
      final Map<String, Plans> fronts) {
    writeRun(store, benchmark, run, fronts, FACTORS);
  }

  /** {@link #writeRun(RecordsStore, String, int, Map)} with other factors. */
  static void writeRun(
      final RecordsStore store,
      final String benchmark,
      final int run,
      final Map<String, Plans> fronts,
      final Map<String, Map<String, Double>> factors) {
    final String[] size = benchmark.substring("inst".length()).split("-");
    final int t = Integer.parseInt(size[0]);
    final int e = Integer.parseInt(size[1]);
    final Map<String, RunRecord> records = new LinkedHashMap<>();
    for (final Map.Entry<String, Plans> entry : fronts.entrySet()) {
      final RunRecord record = record(benchmark, run, entry.getKey(), entry.getValue(), t, e);
      store.write(record);
      records.put(entry.getKey(), record);
    }
    store.write(StudyJudging.summarise(records, factors));
  }

  static RunRecord record(
      final String benchmark,
      final int run,
      final String approach,
      final Plans plans,
      final int t,
      final int e) {
    final boolean failed = plans == FAILED;
    final int size = plans.promises().length;
    final double[][] ratio = new double[size][];
    for (int p = 0; p < size; p++) {
      ratio[p] =
          new double[] {
            plans.realised()[p][0] / plans.promises()[p][0],
            plans.realised()[p][1] / plans.promises()[p][1]
          };
    }
    final boolean base = StudySummary.BASES.containsValue(approach);
    return new RunRecord(
        RunRecord.SCHEMA,
        benchmark,
        run,
        approach,
        failed ? RunRecord.FAILED : RunRecord.OK,
        failed ? RunRecord.NO_FEASIBLE_PLAN : null,
        new RunRecord.RunSeeds(1000 + run, 1),
        new RunRecord.Evaluations(2000, 2000),
        new RunRecord.Timing(1, 1),
        "test",
        "2026-11-28T12:00:00+00:00",
        new RunRecord.InstanceSummary(t, e, "p", List.of(), new double[0], new double[0]),
        new RunRecord.Planning(
            base ? RunRecord.PROMISE_PLAN : RunRecord.PROMISE_P90, new double[0], new double[0][]),
        RunRecord.OBJECTIVES,
        new RunRecord.Front(size, new int[size][e][t], plans.promises(), plans.realised(), ratio),
        RunRecord.Coverage.unknown(),
        null);
  }
}
