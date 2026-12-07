package spsp.analysis.article;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import spsp.planning.ApproachNames;
import spsp.study.StudySummary;

/** The article's words for the study's names, and its way of printing numbers. */
final class Portuguese {

  /** The base guesses, in the study's order. */
  static final Map<String, String> BASES =
      ordered(
          ApproachNames.CONSTANT, "Constante",
          ApproachNames.ANALOGY, "Analogia",
          ApproachNames.REGRESSION, "Regressão");

  /** The calibration rungs, in the ladder's order. */
  static final Map<String, String> RUNGS =
      ordered("mean", "média", "p75", "P75", "p80", "P80", "p90", "P90");

  /** The extra the article shows, outside the ladder. */
  static final Map<String, String> EXTRAS =
      ordered(StudySummary.EXTRAS.get(0), "Regressão sem calibrar");

  /**
   * Whether the article shows a competitor. The probabilistic approach is left out: the article
   * compares promises built from one number per task, and its promise is a P90 over scenarios.
   */
  static boolean inArticle(final String competitor) {
    return !ApproachNames.PROBABILISTIC.equals(competitor);
  }

  /** Analogy's P75 and P80 have the same factor, so the article shows them as one row. */
  static final String FOLDED = "analogy-p80";

  static final String FOLDED_INTO = "analogy-p75";

  static final String FOLDED_LABEL = "Analogia · P75 = P80";

  /** What is printed for a missing value. */
  static final String MISSING = "--";

  /** "Regressão · P80" for {@code regression-p80}; an extra's own label. */
  static String label(final String competitor) {
    if (EXTRAS.containsKey(competitor)) {
      return EXTRAS.get(competitor);
    }
    final int dash = competitor.indexOf('-');
    final String base = dash < 0 ? null : BASES.get(competitor.substring(0, dash));
    final String rung = dash < 0 ? null : RUNGS.get(competitor.substring(dash + 1));
    if (base == null || rung == null) {
      throw new IllegalArgumentException("no Portuguese label for competitor " + competitor);
    }
    return base + " · " + rung;
  }

  /** The row label of a table, with analogy's P75 standing for P80 too. */
  static String rowLabel(final String competitor) {
    return FOLDED_INTO.equals(competitor) ? FOLDED_LABEL : label(competitor);
  }

  /** A base's label. */
  static String base(final String base) {
    final String label = BASES.get(base);
    if (label == null) {
      throw new IllegalArgumentException("no Portuguese label for base " + base);
    }
    return label;
  }

  /**
   * {@code value} with {@code digits} decimals and a decimal comma written for LaTeX ({@code
   * 1{,}25}); "--" when missing. Rounds the exact binary value half to even, keeping the sign of
   * a negative value that rounds to zero.
   */
  static String number(final double value, final int digits) {
    if (Double.isNaN(value)) {
      return MISSING;
    }
    return fixed(value, digits).replace(".", "{,}");
  }

  /** {@code 0.5} as {@code 50\%}. */
  static String percent(final double value) {
    return fixed(100 * value, 0) + "\\%";
  }

  /** An integer count as written, "--" when missing. */
  static String count(final double value) {
    return Double.isNaN(value) ? MISSING : Long.toString((long) value);
  }

  private static String fixed(final double value, final int digits) {
    if (Double.isInfinite(value)) {
      return value > 0 ? "inf" : "-inf";
    }
    final boolean negative = value < 0 || (value == 0 && 1 / value < 0);
    final String magnitude =
        new BigDecimal(Math.abs(value)).setScale(digits, RoundingMode.HALF_EVEN).toPlainString();
    return negative ? "-" + magnitude : magnitude;
  }

  private static Map<String, String> ordered(final String... pairs) {
    final Map<String, String> map = new LinkedHashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      map.put(pairs[i], pairs[i + 1]);
    }
    return Collections.unmodifiableMap(map);
  }

  private Portuguese() {}
}
