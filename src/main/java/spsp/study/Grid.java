package spsp.study;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import spsp.data.Benchmarks;
import spsp.data.Repo;
import spsp.data.TccData;
import spsp.planning.Approaches;

/**
 * Every (benchmark instance, run, approach) of a grid whose record is not stored yet, run on
 * {@code jobs} threads, one optimisation per thread at a time.
 *
 * <p>A stored record is kept when it succeeded or failed for want of a feasible plan, which is a
 * deterministic outcome of its seeds and evaluations; a record that ended in an exception is run
 * again, since its cause may be fixed by now. An exception inside one job is stored as a failed
 * record ({@link Runner}) and the grid goes on. A results folder that holds records of this grid
 * with another number of evaluations is refused before anything runs, so a quick test never mixes
 * with the study; so is one whose run folders hold a record of another schema, whose instances
 * this version does not build. One progress line is printed per finished record.
 *
 * <p>Each record depends on its seeds only, whatever the number of jobs: every optimisation draws
 * from its own thread's generator ({@code spsp.optimisation.PerThreadRandom}).
 *
 * @param benchmarks names in {@code data/instances/} or {@code .conf} paths
 * @param runs the run numbers
 * @param approaches the planning approaches ({@link #defaultApproaches()} leaves out the oracle)
 * @param evaluations the NSGA-II budget of each record
 * @param results the results folder
 * @param jobs how many records run at once
 */
public record Grid(
    List<String> benchmarks,
    List<Integer> runs,
    List<String> approaches,
    int evaluations,
    Path results,
    int jobs) {

  public Grid {
    benchmarks = List.copyOf(new LinkedHashSet<>(benchmarks));
    runs = List.copyOf(new LinkedHashSet<>(runs));
    approaches = List.copyOf(new LinkedHashSet<>(approaches));
  }

  /** What one invocation did. */
  public record Summary(int ran, int skipped, int failed) {}

  /**
   * Every registered approach but the ceilings (the oracle), which run only when named.
   */
  public static List<String> defaultApproaches() {
    return Approaches.names().stream().filter(name -> !Approaches.isCeiling(name)).toList();
  }

  /**
   * Runs the records not stored yet, printing to {@code out} one line before, one per finished
   * record and one after.
   *
   * @throws IllegalArgumentException for an unknown approach or benchmark instance, two benchmark
   *     instances with the same name, a record of another schema in a run folder of this grid, or
   *     stored records of this grid with another number of evaluations; nothing has run then
   */
  public Summary run(final PrintStream out) {
    final List<String> unknown =
        approaches.stream().filter(name -> !Approaches.names().contains(name)).toList();
    if (!unknown.isEmpty()) {
      throw new IllegalArgumentException(
          "unknown approaches " + unknown + "; known: " + Approaches.names());
    }
    final Map<String, String> names = new LinkedHashMap<>();
    for (final String benchmark : benchmarks) {
      // throws on an unknown benchmark instance
      final Path file = Benchmarks.resolve(benchmark, Repo.instancesDir());
      names.put(benchmark, Benchmarks.nameOf(file.toString()));
    }
    if (new LinkedHashSet<>(names.values()).size() < names.size()) {
      throw new IllegalArgumentException(
          "benchmark instances with the same name would share records: " + benchmarks);
    }

    final RecordsStore store = new RecordsStore(results);
    final List<Job> grid = new ArrayList<>();
    for (final int run : runs) {
      for (final String benchmark : benchmarks) {
        for (final String approach : approaches) {
          grid.add(new Job(benchmark, names.get(benchmark), run, approach));
        }
      }
    }
    refuseOtherSchemas(store, grid);
    final List<Job> todo = new ArrayList<>();
    final TreeSet<Integer> otherEvaluations = new TreeSet<>();
    for (final Job job : grid) {
      final RunRecord stored =
          stored(store, store.recordPath(job.name(), job.run(), job.approach()));
      if (stored != null && stored.nEvals().requested() != evaluations) {
        otherEvaluations.add(stored.nEvals().requested());
      }
      if (!done(stored)) {
        todo.add(job);
      }
    }
    if (!otherEvaluations.isEmpty()) {
      throw new IllegalArgumentException(
          results
              + " holds records of this grid with "
              + otherEvaluations
              + " evaluations, not "
              + evaluations
              + "; use another --results directory or remove them");
    }

    final int skipped = grid.size() - todo.size();
    final int workers = Math.max(1, Math.min(jobs, todo.size()));
    out.printf(
        Locale.ROOT,
        "grid: %d jobs (%d benchmark instances x %d runs x %d approaches), %d stored, %d to run"
            + " on %d workers with %d evaluations each%n",
        grid.size(),
        benchmarks.size(),
        runs.size(),
        approaches.size(),
        skipped,
        todo.size(),
        workers,
        evaluations);
    out.flush();
    final Progress progress = new Progress(todo.size(), out);
    if (!todo.isEmpty()) {
      runAll(todo, workers, store, progress);
    }
    out.printf(
        Locale.ROOT,
        "done: %d run (%d failed), %d skipped in %s%n",
        todo.size(),
        progress.failed,
        skipped,
        clock(progress.elapsed()));
    out.flush();
    return new Summary(todo.size(), skipped, progress.failed);
  }

  private void runAll(
      final List<Job> todo, final int workers, final RecordsStore store, final Progress progress) {
    final TccData data = TccData.load();
    final String codeVersion = Runner.codeVersion();
    final ExecutorService pool = Executors.newFixedThreadPool(workers, threads());
    try {
      final CompletionService<RunRecord> finished = new ExecutorCompletionService<>(pool);
      for (final Job job : todo) {
        finished.submit(
            () ->
                Runner.runOne(
                    job.benchmark(),
                    job.run(),
                    job.approach(),
                    evaluations,
                    store,
                    data,
                    true,
                    codeVersion));
      }
      for (int i = 0; i < todo.size(); i++) {
        progress.finished(finished.take().get());
      }
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("the grid was interrupted", e);
    } catch (final ExecutionException e) {
      // only what Runner does not record (for example a record that cannot be written)
      if (e.getCause() instanceof RuntimeException runtime) {
        throw runtime;
      }
      if (e.getCause() instanceof Error error) {
        throw error;
      }
      throw new IllegalStateException(e.getCause());
    } finally {
      pool.shutdownNow();
    }
  }

  /**
   * Refuses the grid when a run folder it would write to holds a record of another schema: its
   * instance is not the one this version builds, so judging the
   * run would mix the two.
   */
  private void refuseOtherSchemas(final RecordsStore store, final List<Job> grid) {
    final Set<Path> runDirs = new LinkedHashSet<>();
    grid.forEach(job -> runDirs.add(store.runDir(job.name(), job.run())));
    for (final Path runDir : runDirs) {
      for (final Path path : store.recordFiles(runDir)) {
        final RunRecord record = stored(store, path);
        if (record != null && record.schema() != RunRecord.SCHEMA) {
          throw new IllegalArgumentException(
              results
                  + " holds records of another schema ("
                  + path
                  + ": schema "
                  + record.schema()
                  + ", not "
                  + RunRecord.SCHEMA
                  + "); use another --results directory or remove them");
        }
      }
    }
  }

  /** The stored record at a path, or null when there is none or it cannot be read. */
  private static RunRecord stored(final RecordsStore store, final Path path) {
    if (!Files.isRegularFile(path)) {
      return null;
    }
    try {
      return store.read(path);
    } catch (final RuntimeException e) {
      return null;
    }
  }

  private static boolean done(final RunRecord record) {
    return record != null && (record.isOk() || !record.endedInException());
  }

  private static ThreadFactory threads() {
    final AtomicInteger count = new AtomicInteger();
    return task -> {
      final Thread thread = new Thread(task, "grid-" + count.incrementAndGet());
      thread.setDaemon(true);
      return thread;
    };
  }

  /** {@code H:MM:SS}, the seconds rounded half to even. */
  static String clock(final double seconds) {
    final long total = (long) Math.rint(seconds);
    return String.format(
        Locale.ROOT, "%d:%02d:%02d", total / 3600, (total / 60) % 60, total % 60);
  }

  /** One cell of the grid. */
  private record Job(String benchmark, String name, int run, String approach) {}

  /** One line per finished record, the time left estimated from the mean time per record. */
  private static final class Progress {
    private final int total;
    private final PrintStream out;
    private final long started = System.nanoTime();
    private int done;
    private int failed;

    Progress(final int total, final PrintStream out) {
      this.total = total;
      this.out = out;
    }

    double elapsed() {
      return (System.nanoTime() - started) / 1e9;
    }

    void finished(final RunRecord record) {
      done++;
      if (!record.isOk()) {
        failed++;
      }
      final double elapsed = elapsed();
      final double left = elapsed / done * (total - done);
      out.printf(
          Locale.ROOT,
          "[%d/%d] %s run %02d %s: %s%s in %.1fs | elapsed %s, about %s left%n",
          done,
          total,
          record.benchmark(),
          record.run(),
          record.approach(),
          record.status(),
          record.isOk() ? "" : " (" + record.reason() + ")",
          record.timing().totalS(),
          clock(elapsed),
          clock(left));
      out.flush();
    }
  }
}
