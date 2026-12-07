package spsp.instance;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import spsp.data.Benchmark;
import spsp.data.Benchmarks;
import spsp.data.Issue;
import spsp.data.Repo;
import spsp.data.TccData;
import spsp.study.Seeds;

/** The instance builder on the data. */
class InstanceBuilderTest {

  private static TccData data;

  @BeforeAll
  static void load() {
    data = TccData.load();
  }

  /** The rows of a TSV in data/tcc-errors/, by id, read here without TccData. */
  private static Map<String, Map<String, String>> rows(final String file) throws IOException {
    final List<String> lines = Files.readAllLines(Repo.tccDir().resolve(file));
    final List<String> header = Arrays.asList(lines.get(0).split("\t", -1));
    final Map<String, Map<String, String>> rows = new HashMap<>();
    for (final String line : lines.subList(1, lines.size())) {
      final String[] fields = line.split("\t", -1);
      final Map<String, String> row = new HashMap<>();
      for (int i = 0; i < header.size(); i++) {
        row.put(header.get(i), fields[i]);
      }
      rows.put(row.get("id"), row);
    }
    return rows;
  }

  private static Set<String> projectsWithAtLeast(final int nIssues) throws IOException {
    final Map<String, Integer> counts = new HashMap<>();
    for (final Map<String, String> row : rows("similarity-test-predictions.tsv").values()) {
      counts.merge(row.get("project"), 1, Integer::sum);
    }
    return counts.entrySet().stream()
        .filter(entry -> entry.getValue() >= nIssues)
        .map(Map.Entry::getKey)
        .collect(Collectors.toSet());
  }

  /**
   * The study's run seed. The first draws of java.util.Random are nearly equal for adjacent seeds,
   * so the tests draw with the seeds the study uses (SHA-256 derived, never adjacent).
   */
  private static long runSeed(final Benchmark benchmark, final int run) {
    return Seeds.runSeed(benchmark.name(), run);
  }

  @ParameterizedTest
  @ValueSource(strings = {"inst10-5-10-5", "inst30-15-10-7"})
  void bindsDistinctTestIssuesOfOneSourceProjectWithAtLeastTTestIssues(final String name)
      throws IOException {
    final Benchmark benchmark = Benchmarks.load(name);
    final Set<String> eligible = projectsWithAtLeast(benchmark.nTasks());
    final Set<String> testIds = rows("similarity-test-predictions.tsv").keySet();
    final Set<String> chosen = new HashSet<>();
    for (int run = 0; run < 20; run++) {
      final Instance instance = InstanceBuilder.build(benchmark, runSeed(benchmark, run), data);
      assertTrue(eligible.contains(instance.sourceProject()));
      assertEquals(benchmark.nTasks(), instance.issues().size());
      assertEquals(
          Set.of(instance.sourceProject()),
          instance.issues().stream().map(Issue::project).collect(Collectors.toSet()));
      assertEquals(
          benchmark.nTasks(),
          instance.issues().stream().map(Issue::id).collect(Collectors.toSet()).size());
      assertTrue(instance.issues().stream().allMatch(issue -> testIds.contains(issue.id())));
      chosen.add(instance.sourceProject());
    }
    assertTrue(chosen.size() > 1, "the seed should pick different source projects");
  }

  @Test
  void eligibleSourceProjectsMatchAdr0009() throws IOException {
    assertEquals(
        List.of(25, 13, 8),
        List.of(
            projectsWithAtLeast(10).size(),
            projectsWithAtLeast(20).size(),
            projectsWithAtLeast(30).size()));
  }

  @Test
  void theSameSeedBuildsTheSameInstanceAndAnotherRunAnotherOne() {
    final Benchmark benchmark = Benchmarks.load("inst10-5-10-5");
    final Instance first = InstanceBuilder.build(benchmark, runSeed(benchmark, 7), data);
    final Instance again = InstanceBuilder.build(benchmark, runSeed(benchmark, 7), data);
    final Instance other = InstanceBuilder.build(benchmark, runSeed(benchmark, 8), data);

    assertEquals(first.sourceProject(), again.sourceProject());
    assertEquals(first.issues(), again.issues());
    assertArrayEquals(first.experience(), again.experience());
    assertArrayEquals(first.salaries(), again.salaries());
    assertNotEquals(first.issues(), other.issues());
    assertFalse(Arrays.equals(first.experience(), other.experience()));
  }

  @Test
  void eachEmployeeGetsAnExperienceDrawnFromTheStudyValues() {
    final Benchmark benchmark = Benchmarks.load("inst10-5-10-5");
    final Set<Double> pool =
        Arrays.stream(data.experience()).boxed().collect(Collectors.toSet());
    for (int run = 0; run < 20; run++) {
      final Instance instance = InstanceBuilder.build(benchmark, runSeed(benchmark, run), data);
      assertEquals(benchmark.nEmployees(), instance.experience().length);
      assertTrue(Arrays.stream(instance.experience()).allMatch(pool::contains));
    }
  }

  @Test
  void recordsEachBoundIssueWithItsTypeEstimateAndObservedDuration() throws IOException {
    final Benchmark benchmark = Benchmarks.load("inst10-5-10-5");
    final long seed = runSeed(benchmark, 3);
    final Instance instance = InstanceBuilder.build(benchmark, seed, data);
    final Map<String, Map<String, String>> predictions = rows("similarity-test-predictions.tsv");
    final Map<String, Map<String, String>> types = rows("issue-types.tsv");

    for (final Issue issue : instance.issues()) {
      final Map<String, String> row = predictions.get(issue.id());
      assertEquals(row.get("key"), issue.key());
      assertEquals(row.get("project"), issue.project());
      assertEquals(types.get(issue.id()).get("issue_type"), issue.issueType());
      assertEquals(
          Double.parseDouble(row.get("own_with_similarity_before_pressure")), issue.estimate());
      assertEquals(Double.parseDouble(row.get("observed_business_days")), issue.observed());
    }
    assertArrayEquals(
        instance.issues().stream().mapToDouble(Issue::estimate).toArray(), instance.estimates());
    assertArrayEquals(
        instance.issues().stream().mapToDouble(Issue::observed).toArray(), instance.observed());
    assertEquals(seed, instance.seed().orElseThrow());
  }

  @Test
  void keepsTheBenchmarkStructure() {
    final Benchmark benchmark = Benchmarks.load("inst10-5-10-5");
    final Instance instance = InstanceBuilder.build(benchmark, runSeed(benchmark, 0), data);

    assertEquals("inst10-5-10-5", instance.benchmark());
    assertArrayEquals(benchmark.predecessors(), instance.predecessors());
    assertArrayEquals(benchmark.requiredSkills(), instance.requiredSkills());
    assertArrayEquals(benchmark.employeeSkills(), instance.employeeSkills());
  }

  @ParameterizedTest
  @ValueSource(strings = {"inst10-5-10-5", "inst30-15-10-7"})
  void salariesGrowWithExperienceFromTheBenchmarkMinimumToItsMaximum(final String name) {
    final Benchmark benchmark = Benchmarks.load(name);
    final double min = Arrays.stream(benchmark.salaries()).min().orElseThrow();
    final double max = Arrays.stream(benchmark.salaries()).max().orElseThrow();
    for (int run = 0; run < 20; run++) {
      final Instance instance = InstanceBuilder.build(benchmark, runSeed(benchmark, run), data);
      final double[] experience = instance.experience();
      final double[] salaries = instance.salaries();
      final Integer[] order = new Integer[experience.length];
      for (int i = 0; i < order.length; i++) {
        order[i] = i;
      }
      Arrays.sort(order, (a, b) -> Double.compare(experience[a], experience[b]));
      for (int k = 1; k < order.length; k++) {
        assertTrue(salaries[order[k]] >= salaries[order[k - 1]]);
      }
      assertEquals(min, salaries[order[0]], 1e-9 * min);
      assertEquals(max, salaries[order[order.length - 1]], 1e-9 * max);
    }
  }

  @Test
  void salaryCurveIsConcaveInExperience() {
    // pool {0, 99, 9999}: ln(1 + 99) lies halfway between ln(1 + 0) and ln(1 + 9999), so once both
    // extremes are drawn an employee with 99 LoC earns the middle of the salary range
    final Benchmark benchmark = Benchmarks.load("inst10-5-10-5");
    final TccData small = withExperience(0.0, 99.0, 9999.0);
    final double middle = middleSalary(benchmark);
    int checked = 0;
    for (int run = 0; run < 50; run++) {
      final Instance instance = InstanceBuilder.build(benchmark, runSeed(benchmark, run), small);
      final Set<Double> drawn =
          Arrays.stream(instance.experience()).boxed().collect(Collectors.toSet());
      if (drawn.containsAll(Set.of(0.0, 99.0, 9999.0))) {
        for (int i = 0; i < instance.nEmployees(); i++) {
          if (instance.experience()[i] == 99.0) {
            assertEquals(middle, instance.salaries()[i], 1e-7 * middle);
          }
        }
        checked++;
      }
    }
    assertTrue(checked > 0);
  }

  @Test
  void equalExperienceGivesEqualSalary() {
    final Benchmark benchmark = Benchmarks.load("inst10-5-10-5");
    final TccData small = withExperience(0.0, 5000.0);
    for (int run = 0; run < 20; run++) {
      final Instance instance = InstanceBuilder.build(benchmark, runSeed(benchmark, run), small);
      final Map<Double, Set<Double>> salariesByExperience = new HashMap<>();
      for (int i = 0; i < instance.nEmployees(); i++) {
        salariesByExperience
            .computeIfAbsent(instance.experience()[i], e -> new HashSet<>())
            .add(instance.salaries()[i]);
      }
      assertTrue(salariesByExperience.values().stream().allMatch(set -> set.size() == 1));
    }
  }

  @Test
  void whenEveryEmployeeHasTheSameExperienceAllEarnTheMiddleOfTheSalaryRange() {
    final Benchmark benchmark = Benchmarks.load("inst10-5-10-5");
    final Instance instance =
        InstanceBuilder.build(benchmark, runSeed(benchmark, 0), withExperience(1234.0));

    final double middle = middleSalary(benchmark);
    for (final double salary : instance.salaries()) {
      assertEquals(middle, salary, 1e-7 * middle);
    }
  }

  @Test
  void anInstanceBuiltByHandKeepsItsGivenSalariesAndHasNoExperience() {
    // what the original Malaga instance of the sanity check relies on: its salaries pass through
    final Benchmark benchmark = Benchmarks.load("inst10-5-10-5");
    final Instance instance = Instance.of(benchmark);

    assertArrayEquals(benchmark.salaries(), instance.salaries());
    assertNull(instance.experience());
    assertTrue(instance.issues().isEmpty());
    assertTrue(instance.seed().isEmpty());
  }

  private static TccData withExperience(final double... experience) {
    return new TccData(data.training(), data.test(), experience);
  }

  private static double middleSalary(final Benchmark benchmark) {
    return (Arrays.stream(benchmark.salaries()).min().orElseThrow()
            + Arrays.stream(benchmark.salaries()).max().orElseThrow())
        / 2;
  }
}
