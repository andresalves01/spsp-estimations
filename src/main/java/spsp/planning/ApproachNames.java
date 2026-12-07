package spsp.planning;

import java.util.List;

/**
 * The planning approaches' names, as records, study summaries, the launcher and the article spell
 * them. The three base guesses are {@link #CONSTANT}, {@link #ANALOGY} and {@link
 * #REGRESSION}; {@link #PROBABILISTIC} is an extra; {@link #ORACLE} is the ceiling, which plans
 * with the observed durations and runs only when named.
 *
 * <p>The registry of what each approach does ({@link Approaches}) keys its entries by these names.
 */
public final class ApproachNames {

  public static final String CONSTANT = "constant";
  public static final String ANALOGY = "analogy";
  public static final String REGRESSION = "regression";
  public static final String PROBABILISTIC = "probabilistic";
  public static final String ORACLE = "oracle";

  /** Every approach, in the order the study lists them. */
  public static final List<String> ALL =
      List.of(CONSTANT, ANALOGY, REGRESSION, PROBABILISTIC, ORACLE);

  /** The ceilings: they read the observed durations, so a grid runs them only when named. */
  public static final List<String> CEILINGS = List.of(ORACLE);

  private ApproachNames() {}
}
