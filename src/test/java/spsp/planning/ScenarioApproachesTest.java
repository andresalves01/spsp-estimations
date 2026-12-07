package spsp.planning;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import spsp.data.Benchmark;
import spsp.data.Benchmarks;
import spsp.data.Issue;
import spsp.data.TccData;
import spsp.instance.Instance;
import spsp.instance.InstanceBuilder;
import spsp.study.RunRecord;
import spsp.study.Seeds;

/**
 * The probabilistic approach. Error factors are read back from the
 * scenarios as scenario effort / estimate.
 */
class ScenarioApproachesTest {

  private static final int N_SCENARIOS = 100;
  private static final Set<String> POOLED = Set.of("Unknown", "Wish", "Test");

  private static TccData data;
  private static Instance instance;

  @BeforeAll
  static void load() {
    data = TccData.load();
    instance =
        InstanceBuilder.build(
            Benchmarks.load("inst10-5-10-5"), Seeds.runSeed("inst10-5-10-5", 0), data);
  }

  /** The approach seed the study gives the probabilistic approach in a run of inst10-5-10-5. */
  private static long seedOfRun(final int run) {
    return Seeds.approachSeed(Seeds.runSeed("inst10-5-10-5", run), ApproachNames.PROBABILISTIC);
  }

  private static PlanningInputs probabilistic(
      final Instance planned, final List<Issue> training, final long seed) {
    return Approaches.get(ApproachNames.PROBABILISTIC).plan(planned, training, seed);
  }

  /** The same instance with its bound issues relabelled to the given issue types, one per task. */
  private static Instance withTypes(final Instance planned, final List<String> types) {
    final List<Issue> issues = new ArrayList<>();
    for (int task = 0; task < types.size(); task++) {
      final Issue issue = planned.issues().get(task);
      issues.add(
          new Issue(
              issue.id(),
              issue.key(),
              issue.project(),
              types.get(task),
              issue.estimate(),
              issue.analogy(),
              issue.observed()));
    }
    return planned.withIssues(issues);
  }

  /** Training issues whose error factors (observed / estimate) are the given ones, per type. */
  private static List<Issue> trainingWithFactors(final Map<String, double[]> factorsByType) {
    final List<Issue> training = new ArrayList<>();
    factorsByType.forEach(
        (type, factors) -> {
          for (int k = 0; k < factors.length; k++) {
            final double estimate = 2.0 + k; // any positive estimate: only the ratio matters
            training.add(
                new Issue(
                    type + "-" + k,
                    type + "-" + k,
                    "p",
                    type,
                    estimate,
                    Double.NaN,
                    estimate * factors[k]));
          }
        });
    return training;
  }

  /** S x T factors: each scenario effort over its task's estimate. */
  private static double[][] factorsOf(final PlanningInputs planning, final Instance planned) {
    final double[] estimates = planned.estimates();
    final double[][] efforts = planning.scenarioEfforts();
    final double[][] factors = new double[efforts.length][estimates.length];
    for (int s = 0; s < efforts.length; s++) {
      for (int task = 0; task < estimates.length; task++) {
        factors[s][task] = efforts[s][task] / estimates[task];
      }
    }
    return factors;
  }

  private static double[] column(final double[][] matrix, final int task) {
    return Arrays.stream(matrix).mapToDouble(row -> row[task]).toArray();
  }

  /** Every value is one of the pool's, up to the rounding of effort / estimate. */
  private static void assertDrawnFrom(final double[] values, final double[] pool) {
    for (final double value : values) {
      final double nearest =
          Arrays.stream(pool)
              .boxed()
              .min((a, b) -> Double.compare(Math.abs(a - value), Math.abs(b - value)))
              .orElseThrow();
      assertEquals(nearest, value, 1e-12 * Math.abs(nearest), value + " is not in the pool");
    }
  }

  private static Set<Double> rounded(final double[] values) {
    final Set<Double> set = new TreeSet<>();
    for (final double value : values) {
      set.add(Math.round(value * 1e9) / 1e9);
    }
    return set;
  }

  @Test
  void factorsOfATaskComeFromItsTypePoolAndRareTypesUseThePooledFactors() {
    final Map<String, double[]> pools = new LinkedHashMap<>();
    pools.put("Bug", new double[] {0.5, 1.5});
    pools.put("Task", new double[] {3.0, 4.0});
    pools.put("Improvement", new double[] {0.25});
    pools.put("Unknown", new double[] {7.0});
    pools.put("Wish", new double[] {11.0});
    pools.put("Test", new double[] {13.0});
    final double[] pooled =
        pools.values().stream().flatMapToDouble(Arrays::stream).toArray();
    final List<String> types =
        List.of(
            "Bug", "Task", "Improvement", "Unknown", "Wish", "Test", "Bug", "Task", "Unknown",
            "Bug");
    final Instance relabelled = withTypes(instance, types);

    final PlanningInputs planning =
        probabilistic(relabelled, trainingWithFactors(pools), seedOfRun(11));

    final double[][] factors = factorsOf(planning, relabelled);
    assertEquals(N_SCENARIOS, factors.length);
    assertEquals(relabelled.nTasks(), factors[0].length);
    for (int task = 0; task < types.size(); task++) {
      final double[] drawn = column(factors, task);
      if (POOLED.contains(types.get(task))) {
        assertDrawnFrom(drawn, pooled);
        // pooled, not the type's own few factors: over 100 draws other types' factors show up
        assertTrue(rounded(drawn).size() > 1);
      } else {
        assertDrawnFrom(drawn, pools.get(types.get(task)));
      }
    }
    // each factor of a two-value pool is drawn, not always the same one
    assertEquals(Set.of(0.5, 1.5), rounded(column(factors, 0)));
  }

  @Test
  void theSameSeedDrawsTheSame100ScenariosAndAnotherSeedDrawsOthers() {
    final PlanningInputs first = probabilistic(instance, data.training(), seedOfRun(0));
    final PlanningInputs again = probabilistic(instance, data.training(), seedOfRun(0));
    final PlanningInputs other = probabilistic(instance, data.training(), seedOfRun(1));

    assertEquals(N_SCENARIOS, first.nScenarios());
    assertArrayEquals(first.scenarioEfforts(), again.scenarioEfforts());
    for (int s = 0; s < N_SCENARIOS; s++) {
      assertFalse(Arrays.equals(first.scenarioEfforts()[s], other.scenarioEfforts()[s]));
    }
  }

  @Test
  void plansOnTheEstimatesAndPromisesTheP90() {
    final PlanningInputs planning = probabilistic(instance, data.training(), seedOfRun(0));

    assertArrayEquals(
        instance.issues().stream().mapToDouble(Issue::estimate).toArray(),
        planning.planEfforts());
    assertEquals(RunRecord.PROMISE_P90, planning.promise());
  }

  @Test
  void factorsOnTheTrainingDataComeFromTheTypePools() {
    final Benchmark benchmark = Benchmarks.load("inst30-15-10-7");
    final List<Issue> training = data.training();
    final double[] all = training.stream().mapToDouble(i -> i.observed() / i.estimate()).toArray();
    for (int run = 0; run < 5; run++) {
      final long runSeed = Seeds.runSeed(benchmark.name(), run);
      final Instance built = InstanceBuilder.build(benchmark, runSeed, data);
      final double[][] factors =
          factorsOf(
              probabilistic(
                  built,
                  training,
                  Seeds.approachSeed(runSeed, ApproachNames.PROBABILISTIC)),
              built);
      for (int task = 0; task < built.nTasks(); task++) {
        final String type = built.issues().get(task).issueType();
        final double[] pool =
            POOLED.contains(type)
                ? all
                : training.stream()
                    .filter(i -> i.issueType().equals(type))
                    .mapToDouble(i -> i.observed() / i.estimate())
                    .toArray();
        assertDrawnFrom(column(factors, task), pool);
      }
    }
  }
}
