package spsp.cli;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import spsp.data.Repo;
import spsp.optimisation.Optimiser;
import spsp.sanity.SanityCheck;
import spsp.sanity.SanityFigures;
import spsp.sanity.SanityResult;

/**
 * {@code spsp sanity-check [--benchmark NAME]... [--runs N] [--evals N] [--jobs N] [--figures
 * DIR]}: the deterministic NSGA-II on original Malaga instances, the 50% attainment surface and
 * the best front of each written as CSV with a pgfplots document, and the ranges reached printed.
 */
final class SanityCheckCommand implements CommandRunner {

  @Override
  public void run(final Arguments arguments) throws Exception {
    final List<String> names =
        arguments.has("benchmark")
            ? arguments.strings("benchmark")
            : SanityCheck.DEFAULT_BENCHMARKS;
    final int runs = positive(arguments, "runs", SanityCheck.DEFAULT_RUNS);
    final int evaluations = positive(arguments, "evals", Optimiser.DEFAULT_EVALUATIONS);
    final int jobs = positive(arguments, "jobs", 1);
    final Path figures = arguments.path("figures").orElse(Repo.resultsDir().resolve("sanity"));

    for (final String name : names) {
      try {
        SanityCheck.load(name);
      } catch (final IllegalArgumentException e) {
        throw new CommandFailedException("sanity-check: " + e.getMessage());
      }
    }
    final List<SanityResult> results = SanityCheck.run(names, runs, evaluations, jobs);
    SanityFigures.write(results, figures);

    System.out.println(
        "instance             paper name  runs  failed  best front: cost / duration (months)"
            + "               50%-attainment: cost / duration (months)       continuous cost"
            + " floor");
    for (final SanityResult result : results) {
      System.out.println(
          String.format(
              Locale.US,
              "%-20s %-11s %4d %7d  %-48s %-48s %,.0f",
              result.benchmark().name(),
              result.paperName(),
              result.fronts().size(),
              result.failures(),
              span(result.bestFront()),
              span(result.attainment()),
              result.continuousCostFloor()));
      System.out.println(
          "  " + figures.resolve(SanityFigures.pictureFile(result.benchmark().name())));
    }
    System.out.println("  " + figures.resolve(SanityFigures.DOCUMENT));
  }

  private static int positive(final Arguments arguments, final String name, final int fallback)
      throws UsageException {
    final int value = arguments.integer(name).orElse(fallback);
    if (value < 1) {
      throw new UsageException("--" + name + " must be at least 1, got " + value);
    }
    return value;
  }

  /** Cost range / duration range of a front. */
  private static String span(final double[][] points) {
    if (points.length == 0) {
      return "none";
    }
    double c0 = Double.POSITIVE_INFINITY;
    double c1 = Double.NEGATIVE_INFINITY;
    double d0 = Double.POSITIVE_INFINITY;
    double d1 = Double.NEGATIVE_INFINITY;
    for (final double[] point : points) {
      c0 = Math.min(c0, point[0]);
      c1 = Math.max(c1, point[0]);
      d0 = Math.min(d0, point[1]);
      d1 = Math.max(d1, point[1]);
    }
    return String.format(Locale.US, "%,.0f-%,.0f / %.1f-%.1f", c0, c1, d0, d1);
  }
}
