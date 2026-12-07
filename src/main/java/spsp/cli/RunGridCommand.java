package spsp.cli;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import spsp.data.Benchmarks;
import spsp.data.Repo;
import spsp.optimisation.Optimiser;
import spsp.planning.Approaches;
import spsp.study.Grid;

/**
 * {@code spsp run-grid [--benchmarks NAME...] [--runs RUN...] [--approaches NAME...] [--evals N]
 * [--jobs N] [--results DIR]}: every (benchmark instance, run, approach) not yet stored ({@link
 * Grid}), by default the 18 benchmark instances, runs 0-29, every approach but the
 * oracle, 100,000 evaluations, one job per core, {@code results/}.
 */
final class RunGridCommand implements CommandRunner {

  /** The runs of the study when {@code --runs} is not given: 0 to 29. */
  static final int DEFAULT_RUNS = 30;

  @Override
  public void run(final Arguments arguments) throws Exception {
    final List<String> approaches =
        arguments.has("approaches") ? arguments.strings("approaches") : Grid.defaultApproaches();
    for (final String approach : approaches) {
      if (!Approaches.names().contains(approach)) {
        throw new UsageException(
            "unknown approach " + approach + "; known: " + String.join(", ", Approaches.names()));
      }
    }
    final Grid grid =
        new Grid(
            arguments.has("benchmarks") ? arguments.strings("benchmarks") : Benchmarks.names(),
            runs(arguments.strings("runs")),
            approaches,
            arguments.integer("evals").orElse(Optimiser.DEFAULT_EVALUATIONS),
            arguments.path("results").orElse(Repo.resultsDir()),
            arguments.integer("jobs").orElse(Runtime.getRuntime().availableProcessors()));
    try {
      grid.run(System.out);
    } catch (final IllegalArgumentException e) {
      // refused before anything ran: an unknown benchmark instance, records of another
      // schema, or records of this grid with another number of evaluations
      throw new CommandFailedException("run-grid: " + e.getMessage());
    }
  }

  /**
   * The runs of {@code --runs}: numbers ({@code 7}) and inclusive ranges ({@code 0-29}), sorted
   * and without repeats; 0 to 29 when none is given. A range's missing end ({@code 3-}) is its
   * start.
   */
  static List<Integer> runs(final List<String> tokens) throws UsageException {
    if (tokens.isEmpty()) {
      final List<Integer> all = new ArrayList<>();
      for (int run = 0; run < DEFAULT_RUNS; run++) {
        all.add(run);
      }
      return all;
    }
    final TreeSet<Integer> runs = new TreeSet<>();
    for (final String token : tokens) {
      final int dash = token.indexOf('-');
      final String first = dash < 0 ? token : token.substring(0, dash);
      final String last =
          dash < 0 || dash == token.length() - 1 ? first : token.substring(dash + 1);
      final int from;
      final int to;
      try {
        from = Integer.parseInt(first);
        to = Integer.parseInt(last);
      } catch (final NumberFormatException e) {
        throw new UsageException("not a run number or range: '" + token + "'");
      }
      if (to < from) {
        throw new UsageException("empty run range: '" + token + "'");
      }
      for (int run = from; run <= to; run++) {
        runs.add(run);
      }
    }
    return List.copyOf(runs);
  }
}
