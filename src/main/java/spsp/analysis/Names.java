package spsp.analysis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import spsp.planning.ApproachNames;
import spsp.study.StudySummary;

/**
 * The analysis's names and English labels, declared once: the base and rung labels, the extras
 * and the comparisons ("Regression · P80" for {@code regression-p80}).
 */
final class Names {

  static final Map<String, String> BASE_LABELS =
      ordered("constant", "Constant", "analogy", "Analogy", "regression", "Regression");

  static final Map<String, String> RUNG_LABELS =
      ordered("mean", "mean", "p75", "P75", "p80", "P80", "p90", "P90");

  /** One-letter base names, for the by-project table's columns. */
  static final Map<String, String> SHORT_BASES =
      ordered("constant", "C", "analogy", "A", "regression", "R");

  /**
   * An extra row's label. The extras ({@link StudySummary#EXTRAS}) are judged like the
   * competitors from the stored records but outside the calibration ladder, by {@code
   * StudyJudging.extras}.
   */
  record Extra(String name, String label) {}

  static final List<Extra> EXTRAS =
      List.of(
          new Extra(StudySummary.EXTRAS.get(0), "Regression · uncalibrated (extra)"),
          new Extra(StudySummary.EXTRAS.get(1), "Probabilistic (extra)"));

  /** A compared base and its reference base: at each rung, analogy and regression vs constant. */
  record Comparison(String base, String reference) {}

  static final List<Comparison> COMPARISONS =
      List.of(new Comparison("analogy", "constant"), new Comparison("regression", "constant"));

  /**
   * Schedule to the approach whose realised front it is, for the hypervolume: each base's (shared
   * by its rungs), and the probabilistic approach's as an extra measured against the bases'
   * reference front.
   */
  static final Map<String, String> HYPERVOLUME_SCHEDULES = hypervolumeSchedules();

  private Names() {}

  /** "Regression · P80" for regression-p80; an extra's own label. */
  static String competitorLabel(final String name) {
    for (final Extra extra : EXTRAS) {
      if (extra.name().equals(name)) {
        return extra.label();
      }
    }
    final int dash = name.indexOf('-');
    return BASE_LABELS.get(name.substring(0, dash))
        + " · "
        + RUNG_LABELS.get(name.substring(dash + 1));
  }

  /** The twelve competitors, base by base and rung by rung, then the extras. */
  static List<String> competitorOrder() {
    final List<String> order = new ArrayList<>(StudySummary.COMPETITORS);
    EXTRAS.forEach(extra -> order.add(extra.name()));
    return order;
  }

  /** The competitors whose gaps are tested: every analogy and regression rung. */
  static List<String> gapCompetitors() {
    final List<String> names = new ArrayList<>();
    for (final Comparison comparison : COMPARISONS) {
      for (final String rung : StudySummary.RUNGS) {
        names.add(StudySummary.competitorName(comparison.base(), rung));
      }
    }
    return names;
  }

  /** A base's label, or the probabilistic extra's. */
  static String scheduleLabel(final String schedule) {
    return BASE_LABELS.containsKey(schedule)
        ? BASE_LABELS.get(schedule)
        : competitorLabel(schedule);
  }

  private static Map<String, String> hypervolumeSchedules() {
    final Map<String, String> schedules = new LinkedHashMap<>(StudySummary.BASES);
    schedules.put(ApproachNames.PROBABILISTIC, ApproachNames.PROBABILISTIC);
    return schedules;
  }

  private static Map<String, String> ordered(final String... keysAndValues) {
    final Map<String, String> map = new LinkedHashMap<>();
    for (int i = 0; i < keysAndValues.length; i += 2) {
      map.put(keysAndValues[i], keysAndValues[i + 1]);
    }
    return map;
  }
}
