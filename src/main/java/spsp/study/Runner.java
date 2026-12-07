package spsp.study;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import spsp.data.Benchmarks;
import spsp.data.Issue;
import spsp.data.Repo;
import spsp.data.TccData;
import spsp.evaluation.Evaluation;
import spsp.evaluation.Evaluator;
import spsp.instance.Instance;
import spsp.instance.InstanceBuilder;
import spsp.optimisation.FinalFront;
import spsp.optimisation.Optimiser;
import spsp.planning.Approach;
import spsp.planning.Approaches;
import spsp.planning.PlanningInputs;
import spsp.study.RunRecord.BoundIssue;
import spsp.study.RunRecord.Coverage;
import spsp.study.RunRecord.Evaluations;
import spsp.study.RunRecord.Failure;
import spsp.study.RunRecord.Front;
import spsp.study.RunRecord.InstanceSummary;
import spsp.study.RunRecord.Planning;
import spsp.study.RunRecord.RunSeeds;
import spsp.study.RunRecord.Timing;

/**
 * One (benchmark instance, run, approach): build the instance from the run seed, plan it with the
 * approach, run NSGA-II with the approach seed, judge the final front on the observed durations
 * and store one record.
 *
 * <p>A run whose last population holds no feasible plan is stored with status {@link
 * RunRecord#FAILED}, reason {@link RunRecord#NO_FEASIBLE_PLAN} and an empty front. When asked to,
 * an exception (checked or not, a {@link StackOverflowError} or an {@link OutOfMemoryError}, but
 * no other {@link VirtualMachineError}) is stored the same way, with its reason and the innermost
 * frames of its stack trace under {@code error}, instead of being thrown; the record then keeps
 * what was known when it was thrown (the instance, the planning inputs). An unknown benchmark
 * instance or approach always throws, before anything is stored.
 */
public final class Runner {

  /** The innermost stack frames a failure record keeps, per exception of the chain. */
  public static final int TRACE_FRAMES = 8;

  /**
   * Runs one (benchmark instance, run, approach) and stores its record.
   *
   * @param benchmark a name in {@code data/instances/} or a {@code .conf} path
   * @param evaluations the NSGA-II budget
   * @param data the TCC's issues (loaded once by a grid and shared by its jobs)
   * @param recordErrors whether an exception is stored as a failed record instead of thrown
   * @return the stored record
   * @throws IllegalArgumentException for an unknown benchmark instance or approach
   */
  public static RunRecord runOne(
      final String benchmark,
      final int run,
      final String approach,
      final int evaluations,
      final RecordsStore store,
      final TccData data,
      final boolean recordErrors) {
    return runOne(benchmark, run, approach, evaluations, store, data, recordErrors, codeVersion());
  }

  /** As the public {@code runOne}, with the code version given (a grid computes it once). */
  static RunRecord runOne(
      final String benchmark,
      final int run,
      final String approach,
      final int evaluations,
      final RecordsStore store,
      final TccData data,
      final boolean recordErrors,
      final String codeVersion) {
    return runOne(
        benchmark,
        run,
        approach,
        evaluations,
        store,
        data,
        recordErrors,
        codeVersion,
        Approaches.get(approach));
  }

  /**
   * As the public {@code runOne}, with the code version given and the approach's planning done by
   * {@code planner} (a test injects one that fails).
   */
  static RunRecord runOne(
      final String benchmark,
      final int run,
      final String approach,
      final int evaluations,
      final RecordsStore store,
      final TccData data,
      final boolean recordErrors,
      final String codeVersion,
      final Approach planner) {
    final long started = System.nanoTime();
    final Path file = Benchmarks.resolve(benchmark, Repo.instancesDir());
    final String name = Benchmarks.nameOf(file.toString());
    final long runSeed = Seeds.runSeed(name, run);
    final Partial partial =
        new Partial(new RunSeeds(runSeed, Seeds.approachSeed(runSeed, approach)));
    try {
      partial.fill(file, evaluations, data, planner);
    } catch (final Exception | StackOverflowError | OutOfMemoryError e) {
      // one job's failure, a stack overflow or running out of memory included, is recorded and
      // the grid goes on; any other VirtualMachineError stops it
      if (!recordErrors) {
        throw e;
      }
      partial.status = RunRecord.FAILED;
      partial.reason = e.getClass().getSimpleName() + ": " + e.getMessage();
      partial.error = new Failure(e.getClass().getSimpleName(), e.getMessage(), trace(e));
    }
    final RunRecord record =
        new RunRecord(
            RunRecord.SCHEMA,
            name,
            run,
            approach,
            partial.status,
            partial.reason,
            partial.seeds,
            new Evaluations(evaluations, partial.evaluationsDone),
            new Timing(partial.optimisationSeconds, seconds(System.nanoTime() - started)),
            codeVersion,
            now(),
            partial.instance,
            partial.planning,
            RunRecord.OBJECTIVES,
            partial.front,
            partial.coverage,
            partial.error);
    store.write(record);
    return record;
  }

  /**
   * The git commit of the repo, with {@code -dirty} when tracked files have uncommitted changes, or
   * {@code unknown} when git cannot tell.
   */
  public static String codeVersion() {
    final String sha = git("rev-parse", "HEAD");
    final String changes = git("status", "--porcelain", "--untracked-files=no");
    if (sha == null || sha.isEmpty() || changes == null) {
      return "unknown";
    }
    return changes.isEmpty() ? sha : sha + "-dirty";
  }

  /** What a record holds, filled stage by stage, so a failure keeps what was known. */
  private static final class Partial {
    private final RunSeeds seeds;
    private String status = RunRecord.FAILED;
    private String reason;
    private int evaluationsDone;
    private double optimisationSeconds = Double.NaN;
    private InstanceSummary instance = InstanceSummary.empty();
    private Planning planning;
    private Front front = Front.empty();
    private Coverage coverage = Coverage.unknown();
    private Failure error;

    Partial(final RunSeeds seeds) {
      this.seeds = seeds;
    }

    void fill(
        final Path file, final int evaluations, final TccData data, final Approach planner) {
      final Instance built = InstanceBuilder.build(Benchmarks.read(file), seeds.run(), data);
      instance = summary(built);
      final PlanningInputs inputs = planner.plan(built, data.training(), seeds.approach());
      planning = new Planning(inputs.promise(), inputs.planEfforts(), inputs.scenarioEfforts());

      final long optimisationStarted = System.nanoTime();
      final FinalFront result = Optimiser.optimise(built, inputs, evaluations, seeds.approach());
      optimisationSeconds = seconds(System.nanoTime() - optimisationStarted);
      evaluationsDone = result.evaluations();

      front = judge(built, result);
      coverage = coverage(front);
      final boolean failed = result.size() == 0;
      status = failed ? RunRecord.FAILED : RunRecord.OK;
      reason = failed ? RunRecord.NO_FEASIBLE_PLAN : null;
    }
  }

  private static InstanceSummary summary(final Instance instance) {
    final List<BoundIssue> issues = new ArrayList<>();
    for (int task = 0; task < instance.nTasks(); task++) {
      final Issue issue = instance.issues().get(task);
      issues.add(
          new BoundIssue(
              task,
              issue.id(),
              issue.key(),
              issue.project(),
              issue.issueType(),
              issue.estimate(),
              issue.analogy(),
              issue.observed()));
    }
    return new InstanceSummary(
        instance.nTasks(),
        instance.nEmployees(),
        instance.sourceProject(),
        issues,
        instance.experience(),
        instance.salaries());
  }

  /** The front with each plan's realised (cost, duration) on the observed durations. */
  private static Front judge(final Instance instance, final FinalFront result) {
    final Evaluator evaluator = new Evaluator(instance);
    final double[][] observed = {instance.observed()};
    final int plans = result.size();
    final double[][] realised = new double[plans][];
    final double[][] ratio = new double[plans][];
    for (int p = 0; p < plans; p++) {
      final Evaluation evaluation = evaluator.evaluate(result.dedications(p), observed);
      realised[p] = new double[] {evaluation.cost()[0][0], evaluation.duration()[0][0]};
      final double[] promised = result.promises()[p];
      ratio[p] = new double[] {realised[p][0] / promised[0], realised[p][1] / promised[1]};
    }
    return new Front(plans, result.planLevels(), result.promises(), realised, ratio);
  }

  /** Per objective, the share of plans whose realised value is at most the promise. */
  private static Coverage coverage(final Front front) {
    if (front.size() == 0) {
      return Coverage.unknown();
    }
    final int[] covered = new int[2];
    for (int p = 0; p < front.size(); p++) {
      for (int k = 0; k < 2; k++) {
        if (StudyJudging.atMost(front.realised()[p][k], front.promises()[p][k])) {
          covered[k]++;
        }
      }
    }
    return new Coverage(covered[0] / (double) front.size(), covered[1] / (double) front.size());
  }

  /**
   * The exception and the innermost {@value #TRACE_FRAMES} frames of its stack trace, then the
   * same for each cause.
   */
  static String trace(final Throwable error) {
    final StringBuilder text = new StringBuilder();
    Throwable current = error;
    String heading = "";
    while (current != null) {
      text.append(heading).append(current).append('\n');
      final StackTraceElement[] frames = current.getStackTrace();
      for (int i = 0; i < Math.min(TRACE_FRAMES, frames.length); i++) {
        text.append("\tat ").append(frames[i]).append('\n');
      }
      if (frames.length > TRACE_FRAMES) {
        text.append("\t... ").append(frames.length - TRACE_FRAMES).append(" more\n");
      }
      heading = "Caused by: ";
      current = current.getCause() == current ? null : current.getCause();
    }
    return text.toString();
  }

  private static double seconds(final long nanos) {
    return nanos / 1e9;
  }

  private static String now() {
    return OffsetDateTime.now(ZoneOffset.UTC)
        .truncatedTo(ChronoUnit.SECONDS)
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx"));
  }

  /** The trimmed output of a git command run at the repo root, or null when it fails. */
  private static String git(final String... arguments) {
    final List<String> command = new ArrayList<>(List.of("git"));
    command.addAll(List.of(arguments));
    try {
      final Process process =
          new ProcessBuilder(command)
              .directory(Repo.root().toFile())
              .redirectError(ProcessBuilder.Redirect.DISCARD)
              .start();
      final String output;
      try (InputStream in = process.getInputStream()) {
        output = new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
      }
      if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) {
        process.destroyForcibly();
        return null;
      }
      return output;
    } catch (final IOException e) {
      return null;
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      return null;
    }
  }

  private Runner() {}
}
