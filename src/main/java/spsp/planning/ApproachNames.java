package spsp.planning;

import java.util.List;

/** The approach names used in the records, the summaries, the launcher and the article. */
public final class ApproachNames {

  public static final String CONSTANT = "constant";
  public static final String ANALOGY = "analogy";
  public static final String REGRESSION = "regression";
  public static final String PROBABILISTIC = "probabilistic";
  public static final String ORACLE = "oracle";

  /** Every approach, in the order the study lists them. */
  public static final List<String> ALL =
      List.of(CONSTANT, ANALOGY, REGRESSION, PROBABILISTIC, ORACLE);

  /** Approaches that read the observed durations; a grid runs them only when named. */
  public static final List<String> CEILINGS = List.of(ORACLE);

  private ApproachNames() {}
}
