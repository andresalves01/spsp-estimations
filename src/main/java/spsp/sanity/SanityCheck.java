package spsp.sanity;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import spsp.data.Benchmark;
import spsp.data.Benchmarks;
import spsp.data.Repo;
import spsp.optimisation.Optimiser;
import spsp.study.Seeds;

/**
 * The sanity check against Chicano et al. (2011), Figs. 2-6: the deterministic NSGA-II
 * of the study, run several times on each original instance ({@link OriginalInstance}).
 *
 * <p>Each run's seed is derived from ("sanity", benchmark name, run), so the runs are
 * reproducible; each optimisation runs on its own thread.
 */
public final class SanityCheck {

  /** Shen et al. (2016) draw their attainment figure from 31 runs; odd, so the median is a run. */
  public static final int DEFAULT_RUNS = 31;

  /** The instances of Figs. 2-6, then one group-2 instance of each T. */
  public static final List<String> DEFAULT_BENCHMARKS =
      Stream.concat(
              PaperFigure.BY_BENCHMARK.keySet().stream(),
              Stream.of("inst10-5-10-5", "inst20-10-10-5", "inst30-15-10-5"))
          .toList();

  /**
   * A group-1 name from {@code data/instances/chicano-2011-figures}, a group-2 name or a {@code
   * .conf} path.
   *
   * @throws IllegalArgumentException when there is no such instance
   */
  public static Benchmark load(final String nameOrPath) {
    if (Files.isRegularFile(Repo.originalInstancesDir().resolve(nameOrPath + ".conf"))) {
      return Benchmarks.loadOriginal(nameOrPath);
    }
    return Benchmarks.load(nameOrPath);
  }

  /** The seed of one run on one instance. */
  public static long seed(final String benchmark, final int run) {
    return Seeds.derive("sanity", benchmark, run);
  }

  /**
   * Runs NSGA-II {@code runs} times on each instance, {@code jobs} optimisations at a time, and
   * returns one result per instance, in the order given.
   */
  public static List<SanityResult> run(
      final List<String> names, final int runs, final int evaluations, final int jobs)
      throws InterruptedException {
    final List<Benchmark> benchmarks = names.stream().map(SanityCheck::load).toList();
    final ExecutorService pool = Executors.newFixedThreadPool(jobs);
    try {
      final List<List<Future<double[][]>>> futures = new ArrayList<>();
      for (final Benchmark benchmark : benchmarks) {
        final OriginalInstance original = OriginalInstance.of(benchmark);
        final List<Future<double[][]>> ofBenchmark = new ArrayList<>();
        for (int run = 0; run < runs; run++) {
          final long seed = seed(benchmark.name(), run);
          ofBenchmark.add(
              pool.submit(
                  () ->
                      Optimiser.optimise(
                              original.instance(), original.planning(), evaluations, seed)
                          .promises()));
        }
        futures.add(ofBenchmark);
      }
      final List<SanityResult> results = new ArrayList<>();
      for (int b = 0; b < benchmarks.size(); b++) {
        final List<double[][]> fronts = new ArrayList<>();
        for (final Future<double[][]> front : futures.get(b)) {
          fronts.add(get(front));
        }
        results.add(new SanityResult(benchmarks.get(b), List.copyOf(fronts), evaluations));
      }
      return results;
    } finally {
      pool.shutdownNow();
    }
  }

  private static double[][] get(final Future<double[][]> front) throws InterruptedException {
    try {
      return front.get();
    } catch (final ExecutionException e) {
      if (e.getCause() instanceof RuntimeException runtime) {
        throw runtime;
      }
      throw new IllegalStateException(e.getCause());
    }
  }

  private SanityCheck() {}
}
