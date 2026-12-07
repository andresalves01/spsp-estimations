package spsp.cli;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import spsp.data.Benchmarks;
import spsp.data.Repo;
import spsp.data.TccData;
import spsp.optimisation.Optimiser;
import spsp.planning.Approaches;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;
import spsp.study.Runner;

/**
 * {@code spsp run-one --benchmark NAME --run N --approach NAME [--evals N] [--results DIR]}: one
 * record ({@link Runner}), then a summary of it and its path. An exception is not stored: it ends
 * the command.
 */
final class RunOneCommand implements CommandRunner {

  @Override
  public void run(final Arguments arguments) throws Exception {
    final String benchmark = required(arguments, "benchmark");
    final int run =
        arguments.integer("run").orElseThrow(() -> new UsageException("--run is required"));
    final String approach = required(arguments, "approach");
    if (!Approaches.names().contains(approach)) {
      throw new UsageException(
          "unknown approach " + approach + "; known: " + String.join(", ", Approaches.names()));
    }
    try {
      Benchmarks.resolve(benchmark, Repo.instancesDir());
    } catch (final IllegalArgumentException e) {
      throw new CommandFailedException("run-one: " + e.getMessage());
    }
    final RecordsStore store =
        new RecordsStore(arguments.path("results").orElse(Repo.resultsDir()));
    final int evaluations = arguments.integer("evals").orElse(Optimiser.DEFAULT_EVALUATIONS);

    final RunRecord record =
        Runner.runOne(benchmark, run, approach, evaluations, store, TccData.load(), false);

    print(record, store.recordPath(record.benchmark(), record.run(), record.approach()));
  }

  private static String required(final Arguments arguments, final String name)
      throws UsageException {
    return arguments
        .string(name)
        .orElseThrow(() -> new UsageException("--" + name + " is required"));
  }

  private static void print(final RunRecord record, final Path path) {
    final RunRecord.Front front = record.front();
    System.out.printf(
        Locale.ROOT,
        "%s run %d %s: %s | source project %s | %d evaluations in %.1fs | front %d plans%n",
        record.benchmark(),
        record.run(),
        record.approach(),
        record.status(),
        record.instance().sourceProject(),
        record.nEvals().done(),
        record.timing().optimisationS(),
        front.size());
    if (front.size() > 0) {
      System.out.printf(
          Locale.ROOT,
          "  coverage cost %.2f duration %.2f | median realised/promised cost %.2f duration %.2f%n",
          record.coverage().cost(),
          record.coverage().duration(),
          TccData.median(column(front.ratio(), 0)),
          TccData.median(column(front.ratio(), 1)));
    }
    System.out.println(path);
  }

  private static double[] column(final double[][] rows, final int k) {
    return Arrays.stream(rows).mapToDouble(row -> row[k]).toArray();
  }
}
