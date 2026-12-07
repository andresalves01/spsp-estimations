package spsp.planning;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import spsp.data.Benchmarks;
import spsp.data.Issue;
import spsp.data.Repo;
import spsp.data.TccData;
import spsp.instance.Instance;
import spsp.instance.InstanceBuilder;
import spsp.study.RunRecord;
import spsp.study.Seeds;

/**
 * The base guesses and the oracle, learned from the training issues.
 */
class DeterministicApproachesTest {

  private static TccData data;
  private static Instance instance;

  @BeforeAll
  static void load() {
    data = TccData.load();
    instance =
        InstanceBuilder.build(
            Benchmarks.load("inst10-5-10-5"), Seeds.runSeed("inst10-5-10-5", 0), data);
  }

  private static double[] filled(final double value) {
    final double[] values = new double[instance.nTasks()];
    Arrays.fill(values, value);
    return values;
  }

  @Test
  void constantPlansEveryTaskWithTheTrainingMedianAndPromisesThePlan() {
    final PlanningInputs planning =
        Approaches.get(ApproachNames.CONSTANT).plan(instance, data.training(), 1);

    assertArrayEquals(filled(5.0), planning.planEfforts());
    assertArrayEquals(new double[][] {filled(5.0)}, planning.scenarioEfforts());
    assertEquals(RunRecord.PROMISE_PLAN, planning.promise());
  }

  @Test
  void constantIsLearnedFromTheTrainingIssuesItIsGiven() {
    final List<Issue> longer =
        data.training().stream()
            .map(
                issue ->
                    new Issue(
                        issue.id(),
                        issue.key(),
                        issue.project(),
                        issue.issueType(),
                        issue.estimate(),
                        issue.analogy(),
                        issue.observed() * 2))
            .toList();

    final PlanningInputs planning =
        Approaches.get(ApproachNames.CONSTANT).plan(instance, longer, 1);

    assertArrayEquals(filled(10.0), planning.planEfforts());
  }

  @Test
  void regressionPlansEveryTaskWithTheTccGuessOfItsIssueAndPromisesThePlan() throws IOException {
    final Map<String, String> guesses =
        column("similarity-test-predictions.tsv", "own_with_similarity_before_pressure");
    final double[] expected =
        instance.issues().stream()
            .mapToDouble(issue -> Double.parseDouble(guesses.get(issue.id())))
            .toArray();

    final PlanningInputs planning =
        Approaches.get(ApproachNames.REGRESSION).plan(instance, data.training(), 1);

    assertArrayEquals(expected, planning.planEfforts());
    assertArrayEquals(new double[][] {expected}, planning.scenarioEfforts());
    assertEquals(RunRecord.PROMISE_PLAN, planning.promise());
  }

  @Test
  void analogyPlansEveryTaskWithTheAnalogyOfItsIssueAndPromisesThePlan() throws IOException {
    // the TCC column, with the training median (5 days) for the issues that have no analogy
    final Map<String, String> analogies = column("analogy.tsv", "embedding_median_5_inner");
    int boundWithout = 0;
    for (int run = 0; run < 10; run++) {
      final Instance bound =
          InstanceBuilder.build(
              Benchmarks.load("inst10-5-10-5"), Seeds.runSeed("inst10-5-10-5", run), data);
      final double[] expected =
          bound.issues().stream()
              .map(issue -> analogies.get(issue.id()))
              .mapToDouble(value -> value.isEmpty() ? 5.0 : Double.parseDouble(value))
              .toArray();
      boundWithout +=
          (int) bound.issues().stream().filter(i -> analogies.get(i.id()).isEmpty()).count();

      final PlanningInputs planning =
          Approaches.get(ApproachNames.ANALOGY).plan(bound, data.training(), 1);

      assertArrayEquals(expected, planning.planEfforts());
      assertArrayEquals(new double[][] {expected}, planning.scenarioEfforts());
      assertEquals(RunRecord.PROMISE_PLAN, planning.promise());
    }
    assertTrue(boundWithout > 0, "the fallback was exercised");
  }

  @Test
  void theOraclePlansEveryTaskWithTheObservedDurationOfItsIssueAndPromisesThePlan()
      throws IOException {
    // the one approach allowed to read the observed durations, from the test issues
    final Map<String, String> observed =
        column("similarity-test-predictions.tsv", "observed_business_days");
    final double[] expected =
        instance.issues().stream()
            .mapToDouble(issue -> Double.parseDouble(observed.get(issue.id())))
            .toArray();

    final PlanningInputs planning =
        Approaches.get(ApproachNames.ORACLE).plan(instance, data.training(), 1);

    assertArrayEquals(expected, planning.planEfforts());
    assertArrayEquals(new double[][] {expected}, planning.scenarioEfforts());
    assertEquals(RunRecord.PROMISE_PLAN, planning.promise());
  }

  /** One column of a TSV in data/tcc-errors/, by the row's id, read here without TccData. */
  private static Map<String, String> column(final String file, final String name)
      throws IOException {
    final List<String> lines = Files.readAllLines(Repo.tccDir().resolve(file));
    final List<String> header = Arrays.asList(lines.get(0).split("\t", -1));
    final int id = header.indexOf("id");
    final int value = header.indexOf(name);
    final Map<String, String> column = new HashMap<>();
    for (final String line : lines.subList(1, lines.size())) {
      final String[] fields = line.split("\t", -1);
      column.put(fields[id], fields[value]);
    }
    return column;
  }
}
