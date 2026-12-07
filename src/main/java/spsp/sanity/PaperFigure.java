package spsp.sanity;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A figure of Chicano et al. (2011): its number, the paper's instance name and the span of its
 * axis ticks, read off the PDF (pp. 1919-1920) as the first and last tick label of each axis.
 */
public record PaperFigure(
    int number,
    String name,
    double costFrom,
    double costTo,
    double durationFrom,
    double durationTo) {

  /** The paper's figures, by benchmark instance name, in the order of Figs. 2-6. */
  public static final Map<String, PaperFigure> BY_BENCHMARK = byBenchmark();

  /** The paper's figure of the benchmark instance, if it has one. */
  public static Optional<PaperFigure> of(final String benchmark) {
    return Optional.ofNullable(BY_BENCHMARK.get(benchmark));
  }

  private static Map<String, PaperFigure> byBenchmark() {
    final Map<String, PaperFigure> figures = new LinkedHashMap<>();
    figures.put("inst30-15-5", new PaperFigure(2, "i30-15g5", 2_550_000, 2_800_000, 0, 120));
    figures.put("inst10-5-5", new PaperFigure(3, "i10-5g5", 680_000, 820_000, 0, 250));
    figures.put("inst20-15-10", new PaperFigure(4, "i20-15g10", 1_750_000, 1_900_000, 0, 120));
    figures.put("inst30-5-5", new PaperFigure(5, "i30-5g5", 2_550_000, 2_850_000, 0, 1200));
    figures.put("inst10-5-10-7", new PaperFigure(6, "i10-5p7", 700_000, 850_000, 0, 400));
    return Collections.unmodifiableMap(figures);
  }
}
