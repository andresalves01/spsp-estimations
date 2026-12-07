package spsp.study;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import spsp.data.Benchmarks;
import spsp.data.Issue;
import spsp.data.TccData;
import spsp.evaluation.Evaluation;
import spsp.evaluation.Evaluator;
import spsp.instance.Instance;
import spsp.instance.InstanceBuilder;
import spsp.planning.ApproachNames;
import spsp.planning.PlanningInputs;

/**
 * Running one (benchmark instance, run, approach) and storing its record. NSGA-II is stochastic, so
 * these tests check what a record must hold, not the values of the front.
 */
class RunnerTest {

  private static final String SMALL = "inst10-5-10-5";

  @TempDir static Path results;

  private static TccData data;
  private static RecordsStore store;
  private static RunRecord regression;

  @BeforeAll
  static void runRegression() {
    data = TccData.load();
    store = new RecordsStore(results);
    regression = Runner.runOne(SMALL, 0, ApproachNames.REGRESSION, 1500, store, data, false);
  }

  @Test
  void aRunStoresOneRecordWithItsSeedSourceProjectAndTiming() {
    final Path path = store.recordPath(SMALL, 0, ApproachNames.REGRESSION);
    assertTrue(Files.isRegularFile(path));
    assertEquals("regression.json", path.getFileName().toString());
    assertEquals("run-00", path.getParent().getFileName().toString());
    final RunRecord record = store.read(path);
    assertEquals(RunRecord.SCHEMA, record.schema());
    assertEquals(SMALL, record.benchmark());
    assertEquals(0, record.run());
    assertEquals(ApproachNames.REGRESSION, record.approach());
    assertEquals(RunRecord.OK, record.status());
    assertNull(record.reason());
    assertEquals(Seeds.runSeed(SMALL, 0), record.seeds().run());
    assertEquals(
        Seeds.approachSeed(record.seeds().run(), ApproachNames.REGRESSION),
        record.seeds().approach());
    assertNotEquals(record.seeds().run(), record.seeds().approach());
    assertTrue(record.timing().optimisationS() > 0);
    assertTrue(record.timing().totalS() >= record.timing().optimisationS());
    assertEquals(1500, record.nEvals().requested());
    assertEquals(1500, record.nEvals().done());
    assertTrue(record.codeVersion() != null && !record.codeVersion().isBlank());
    assertTrue(record.createdAt().matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\+00:00"));
    assertEquals(RunRecord.OBJECTIVES, record.objectives());
    assertEquals(10, record.instance().issues().size());
    assertEquals(
        Set.of(record.instance().sourceProject()),
        record.instance().issues().stream()
            .map(RunRecord.BoundIssue::project)
            .collect(Collectors.toSet()));
  }

  @Test
  void theRecordRebuildsItsInstanceFromTheRunSeed() {
    final Instance instance = rebuild(regression);

    assertEquals(instance.sourceProject(), regression.instance().sourceProject());
    assertEquals(
        instance.issues().stream().map(Issue::id).toList(),
        regression.instance().issues().stream().map(RunRecord.BoundIssue::id).toList());
    assertEquals(
        List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
        regression.instance().issues().stream().map(RunRecord.BoundIssue::task).toList());
    assertArrayEquals(instance.experience(), regression.instance().experience());
    assertArrayEquals(instance.salaries(), regression.instance().salaries());
    assertEquals(instance.nTasks(), regression.instance().nTasks());
    assertEquals(instance.nEmployees(), regression.instance().nEmployees());
  }

  @Test
  void theFrontHoldsFeasibleNonDominatedPlansTheirPromisesAndRealisedOutcomes() {
    final Instance instance = rebuild(regression);
    final RunRecord.Front front = regression.front();
    final Evaluator evaluator = new Evaluator(instance);

    assertTrue(front.size() > 0);
    assertEquals(front.size(), front.planLevels().length);
    assertEquals(RunRecord.PROMISE_PLAN, regression.planning().promise());
    assertArrayEquals(instance.estimates(), regression.planning().planEfforts());
    for (int p = 0; p < front.size(); p++) {
      final double[] estimated =
          pair(evaluator.evaluate(front.dedications(p), of(instance.estimates())));
      assertArrayEquals(
          new int[] {0, 0},
          evaluator.evaluate(front.dedications(p), of(instance.estimates())).violations()[0]);
      assertArrayEquals(estimated, front.promises()[p], 1e-9 * estimated[0]);
      final double[] observed =
          pair(evaluator.evaluate(front.dedications(p), of(instance.observed())));
      assertArrayEquals(observed, front.realised()[p]);
      assertArrayEquals(
          new double[] {
            front.realised()[p][0] / front.promises()[p][0],
            front.realised()[p][1] / front.promises()[p][1]
          },
          front.ratio()[p]);
      for (int q = 0; q < front.size(); q++) {
        final double[] a = front.promises()[q];
        final double[] b = front.promises()[p];
        assertFalse(
            a[0] <= b[0] && a[1] <= b[1] && (a[0] < b[0] || a[1] < b[1]),
            "plan " + p + " is dominated by plan " + q);
      }
    }
    assertTrue(regression.coverage().cost() >= 0 && regression.coverage().cost() <= 1);
    assertTrue(regression.coverage().duration() >= 0 && regression.coverage().duration() <= 1);
  }

  @Test
  void aRunWithNoFeasiblePlanIsStoredAsAFailureWithoutThrowing(@TempDir final Path folder)
      throws IOException {
    final Path benchmark = writeInfeasibleBenchmark(folder.resolve("infeasible-2-2.conf"));
    final RecordsStore out = new RecordsStore(folder.resolve("out"));

    Runner.runOne(benchmark.toString(), 0, ApproachNames.REGRESSION, 300, out, data, false);

    final RunRecord record =
        out.read(out.recordPath("infeasible-2-2", 0, ApproachNames.REGRESSION));
    assertEquals(RunRecord.FAILED, record.status());
    assertEquals(RunRecord.NO_FEASIBLE_PLAN, record.reason());
    assertNull(record.error());
    assertFalse(record.endedInException());
    assertEquals(0, record.front().size());
    assertNotNull(record.instance().sourceProject());
    assertNotNull(record.planning());
    assertTrue(Double.isNaN(record.coverage().cost()));
    assertTrue(Double.isNaN(record.coverage().duration()));
  }

  @Test
  void anAnalogyRunIsPlannedWithTheAnalogyOfEachBoundIssue(@TempDir final Path folder) {
    final RecordsStore out = new RecordsStore(folder);

    final RunRecord record = Runner.runOne(SMALL, 0, ApproachNames.ANALOGY, 500, out, data, false);

    assertEquals(RunRecord.OK, record.status());
    assertTrue(record.front().size() > 0);
    final Instance instance = rebuild(record);
    final double[] stored =
        record.instance().issues().stream().mapToDouble(RunRecord.BoundIssue::analogy).toArray();
    assertArrayEquals(instance.analogies(), stored);
    assertArrayEquals(stored, record.planning().planEfforts());
    final Evaluator evaluator = new Evaluator(instance);
    for (int p = 0; p < record.front().size(); p++) {
      final double[] onAnalogies =
          pair(evaluator.evaluate(record.front().dedications(p), of(instance.analogies())));
      assertArrayEquals(onAnalogies, record.front().promises()[p], 1e-9 * onAnalogies[0]);
    }
  }

  @Test
  void anOracleRunPlansWithTheObservedDurationsAndMeetsEveryPromise(@TempDir final Path folder) {
    // the ceiling: it plans with what the judge measures
    final RecordsStore out = new RecordsStore(folder);

    final RunRecord record = Runner.runOne(SMALL, 0, ApproachNames.ORACLE, 500, out, data, false);

    assertEquals(RunRecord.OK, record.status());
    assertTrue(record.front().size() > 0);
    final double[] stored =
        record.instance().issues().stream().mapToDouble(RunRecord.BoundIssue::observed).toArray();
    assertArrayEquals(stored, record.planning().planEfforts());
    for (int p = 0; p < record.front().size(); p++) {
      assertArrayEquals(record.front().promises()[p], record.front().realised()[p], 1e-9);
    }
    assertEquals(new RunRecord.Coverage(1.0, 1.0), record.coverage());
  }

  @Test
  void anExceptionIsStoredAsAFailedRecordWithItsReasonAndTheEndOfItsTrace(
      @TempDir final Path folder) throws IOException {
    final Path broken = writeBrokenBenchmark(folder.resolve("broken-1-1.conf"));
    final RecordsStore out = new RecordsStore(folder.resolve("out"));

    Runner.runOne(broken.toString(), 0, ApproachNames.REGRESSION, 300, out, data, true);

    final RunRecord record = out.read(out.recordPath("broken-1-1", 0, ApproachNames.REGRESSION));
    assertEquals(RunRecord.FAILED, record.status());
    assertTrue(record.endedInException());
    assertTrue(record.reason().startsWith("NumberFormatException: "), record.reason());
    assertEquals("NumberFormatException", record.error().type());
    final String trace = record.error().traceback();
    assertTrue(trace.contains("NumberFormatException"), trace);
    assertTrue(trace.contains("Benchmarks.read"), trace);
    assertEquals(0, record.front().size());
    assertNull(record.planning());
    assertEquals(Seeds.runSeed("broken-1-1", 0), record.seeds().run());
    assertEquals(300, record.nEvals().requested());
    assertTrue(record.timing().totalS() > 0);
    assertTrue(record.codeVersion() != null && !record.codeVersion().isBlank());
  }

  @Test
  void aStackOverflowOrOutOfMemoryOrCheckedExceptionInOneRunIsStoredAsAFailedRecord(
      @TempDir final Path folder) {
    final RecordsStore out = new RecordsStore(folder);
    final List<Throwable> thrown =
        List.of(
            new StackOverflowError("too deep"),
            new OutOfMemoryError("no heap"),
            new IOException("disk gone"));

    for (int run = 0; run < thrown.size(); run++) {
      final Throwable error = thrown.get(run);
      final RunRecord record =
          Runner.runOne(
              SMALL, run, ApproachNames.REGRESSION, 300, out, data, true, "abc",
              (instance, training, seed) -> sneakyThrow(error));

      assertEquals(RunRecord.FAILED, record.status());
      assertTrue(record.endedInException());
      final String type = error.getClass().getSimpleName();
      assertEquals(type + ": " + error.getMessage(), record.reason());
      assertEquals(type, record.error().type());
      assertNotNull(record.instance().sourceProject());
      assertNull(record.planning());
      final RunRecord stored = out.read(out.recordPath(SMALL, run, ApproachNames.REGRESSION));
      assertEquals(record.reason(), stored.reason());
      assertEquals(record.error(), stored.error());
    }
  }

  @Test
  void anotherVirtualMachineErrorIsThrownEvenWhenRecordingErrors(@TempDir final Path folder) {
    final RecordsStore out = new RecordsStore(folder);

    assertThrows(
        InternalError.class,
        () ->
            Runner.runOne(
                SMALL, 0, ApproachNames.REGRESSION, 300, out, data, true, "abc",
                (instance, training, seed) -> {
                  throw new InternalError("the virtual machine broke");
                }));
    assertFalse(Files.exists(out.recordPath(SMALL, 0, ApproachNames.REGRESSION)));
  }

  /** Throws any throwable, checked or not, from a lambda that declares none. */
  @SuppressWarnings("unchecked")
  private static <T extends Throwable> PlanningInputs sneakyThrow(final Throwable error)
      throws T {
    throw (T) error;
  }

  @Test
  void withoutRecordingErrorsAnExceptionIsThrownAndNothingIsStored(@TempDir final Path folder)
      throws IOException {
    final Path broken = writeBrokenBenchmark(folder.resolve("broken-1-1.conf"));
    final RecordsStore out = new RecordsStore(folder.resolve("out"));

    assertThrows(
        NumberFormatException.class,
        () -> Runner.runOne(broken.toString(), 0, ApproachNames.REGRESSION, 300, out, data, false));
    assertFalse(Files.exists(out.recordPath("broken-1-1", 0, ApproachNames.REGRESSION)));
  }

  @Test
  void anUnknownApproachOrBenchmarkInstanceThrowsBeforeAnythingIsStored(
      @TempDir final Path folder) {
    final RecordsStore out = new RecordsStore(folder);

    assertThrows(
        IllegalArgumentException.class,
        () -> Runner.runOne(SMALL, 0, "guided-guess", 300, out, data, true));
    assertThrows(
        IllegalArgumentException.class,
        () -> Runner.runOne("inst99-1-1-1", 0, ApproachNames.REGRESSION, 300, out, data, true));
    assertTrue(out.runDirs().isEmpty());
  }

  private static Instance rebuild(final RunRecord record) {
    return InstanceBuilder.build(Benchmarks.load(record.benchmark()), record.seeds().run(), data);
  }

  private static double[][] of(final double[] efforts) {
    return new double[][] {efforts};
  }

  private static double[] pair(final Evaluation evaluation) {
    return new double[] {evaluation.cost()[0][0], evaluation.duration()[0][0]};
  }

  /** Two tasks need skill 1, which neither employee has: no plan can be feasible. */
  static Path writeInfeasibleBenchmark(final Path path) throws IOException {
    Files.write(
        path,
        List.of(
            "task.number=2",
            "employee.number=2",
            "skill.number=2",
            "graph.arc.number=1",
            "graph.arc.0=0 1",
            "task.0.cost=1.0",
            "task.0.skill.number=1",
            "task.0.skill.0=1",
            "task.1.cost=1.0",
            "task.1.skill.number=1",
            "task.1.skill.0=1",
            "employee.0.salary=100.0",
            "employee.0.skill.number=1",
            "employee.0.skill.0=0",
            "employee.1.salary=200.0",
            "employee.1.skill.number=1",
            "employee.1.skill.0=0"));
    return path;
  }

  /** A file the parser cannot read: running it throws. */
  static Path writeBrokenBenchmark(final Path path) throws IOException {
    Files.writeString(path, "task.number=two\n");
    return path;
  }
}
