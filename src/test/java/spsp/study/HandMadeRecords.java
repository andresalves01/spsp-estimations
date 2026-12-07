package spsp.study;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Hand-made stored records: only what judging a run reads is filled in. Promises and realised
 * values are P x 2 (cost, duration).
 */
final class HandMadeRecords {

  static final String NO_FEASIBLE_PLAN = RunRecord.NO_FEASIBLE_PLAN;

  private HandMadeRecords() {}

  /** An ok record of a base guess (it promises its plan values) or of the oracle. */
  static RunRecord planRecord(
      final String approach, final double[][] promises, final double[][] realised) {
    return record(approach, RunRecord.PROMISE_PLAN, promises, realised);
  }

  /** An ok record of the probabilistic approach, which promises the P90 over its scenarios. */
  static RunRecord p90Record(
      final String approach, final double[][] promises, final double[][] realised) {
    return record(approach, RunRecord.PROMISE_P90, promises, realised);
  }

  /** A record that found no feasible plan. */
  static RunRecord failed(final String approach) {
    return new RunRecord(
        RunRecord.SCHEMA,
        "tiny",
        0,
        approach,
        RunRecord.FAILED,
        NO_FEASIBLE_PLAN,
        new RunRecord.RunSeeds(1, 2),
        new RunRecord.Evaluations(100, 100),
        new RunRecord.Timing(1, 1),
        "abc",
        "2026-11-28T12:00:00+00:00",
        instance(),
        new RunRecord.Planning(RunRecord.PROMISE_PLAN, new double[0], new double[0][]),
        RunRecord.OBJECTIVES,
        RunRecord.Front.empty(),
        RunRecord.Coverage.unknown(),
        null);
  }

  /** The oracle plans with the observed durations, so its promises are its realised values. */
  static RunRecord oracle(final double[][] realised) {
    return planRecord("oracle", realised, realised);
  }

  /** {@code plans} rows of (value, value). */
  static double[][] same(final double value, final int plans) {
    final double[][] front = new double[plans][];
    for (int i = 0; i < plans; i++) {
      front[i] = new double[] {value, value};
    }
    return front;
  }

  /** {@code plans} copies of {@code row}. */
  static double[][] times(final int plans, final double... row) {
    final double[][] front = new double[plans][];
    for (int i = 0; i < plans; i++) {
      front[i] = row.clone();
    }
    return front;
  }

  /** The run's records by approach, in the order given. */
  static Map<String, RunRecord> run(final RunRecord... records) {
    final Map<String, RunRecord> run = new LinkedHashMap<>();
    for (final RunRecord record : records) {
      run.put(record.approach(), record);
    }
    return run;
  }

  /** Base to rung to factor, from base, rung, factor triples in order. */
  static Map<String, Map<String, Double>> factors(final Object... baseRungFactor) {
    final Map<String, Map<String, Double>> factors = new LinkedHashMap<>();
    for (int i = 0; i < baseRungFactor.length; i += 3) {
      factors
          .computeIfAbsent((String) baseRungFactor[i], base -> new LinkedHashMap<>())
          .put((String) baseRungFactor[i + 1], ((Number) baseRungFactor[i + 2]).doubleValue());
    }
    return factors;
  }

  private static RunRecord record(
      final String approach,
      final String promise,
      final double[][] promises,
      final double[][] realised) {
    if (promises.length != realised.length) {
      throw new IllegalArgumentException("one realised value per promise");
    }
    final double[][] ratio = new double[promises.length][];
    for (int i = 0; i < promises.length; i++) {
      ratio[i] = new double[] {realised[i][0] / promises[i][0], realised[i][1] / promises[i][1]};
    }
    return new RunRecord(
        RunRecord.SCHEMA,
        "tiny",
        0,
        approach,
        RunRecord.OK,
        null,
        new RunRecord.RunSeeds(1, 2),
        new RunRecord.Evaluations(100, 100),
        new RunRecord.Timing(1, 1),
        "abc",
        "2026-11-28T12:00:00+00:00",
        instance(),
        new RunRecord.Planning(promise, new double[0], new double[0][]),
        RunRecord.OBJECTIVES,
        new RunRecord.Front(
            promises.length, new int[promises.length][0][0], promises, realised, ratio),
        RunRecord.Coverage.unknown(),
        null);
  }

  private static RunRecord.InstanceSummary instance() {
    return new RunRecord.InstanceSummary(0, 0, "P", List.of(), new double[0], new double[0]);
  }
}
