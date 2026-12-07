package spsp.planning;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import spsp.data.Benchmarks;
import spsp.data.Issue;
import spsp.data.TccData;
import spsp.instance.Instance;
import spsp.instance.InstanceBuilder;
import spsp.study.Seeds;

/** The registry, and the observed durations. */
class ApproachesTest {

  private static TccData data;
  private static Instance instance;
  private static Instance tampered;

  @BeforeAll
  static void load() {
    data = TccData.load();
    instance =
        InstanceBuilder.build(
            Benchmarks.load("inst10-5-10-5"), Seeds.runSeed("inst10-5-10-5", 0), data);
    tampered =
        instance.withIssues(
            instance.issues().stream()
                .map(
                    issue ->
                        new Issue(
                            issue.id(),
                            issue.key(),
                            issue.project(),
                            issue.issueType(),
                            issue.estimate(),
                            issue.analogy(),
                            issue.observed() * 10 + 1))
                .toList());
  }

  static Stream<String> competitors() {
    return Approaches.names().stream().filter(name -> !Approaches.isCeiling(name));
  }

  @Test
  void registersEveryApproachOfTheStudyAndMarksTheOracleAsTheCeiling() {
    assertEquals(ApproachNames.ALL, Approaches.names());
    assertEquals(
        ApproachNames.CEILINGS,
        Approaches.names().stream().filter(Approaches::isCeiling).toList());
    assertThrows(IllegalArgumentException.class, () -> Approaches.get("guided-guess"));
  }

  @ParameterizedTest
  @MethodSource("competitors")
  void noApproachOtherThanTheOracleReadsTheObservedDurations(final String name) {
    final PlanningInputs honest = Approaches.get(name).plan(instance, data.training(), 1);
    final PlanningInputs blind = Approaches.get(name).plan(tampered, data.training(), 1);

    assertArrayEquals(honest.planEfforts(), blind.planEfforts());
    assertArrayEquals(honest.scenarioEfforts(), blind.scenarioEfforts());
    assertEquals(honest.promise(), blind.promise());
  }

  @Test
  void theOracleReadsTheObservedDurations() {
    final PlanningInputs honest =
        Approaches.get(ApproachNames.ORACLE).plan(instance, data.training(), 1);
    final PlanningInputs blind =
        Approaches.get(ApproachNames.ORACLE).plan(tampered, data.training(), 1);

    assertFalse(Arrays.equals(honest.planEfforts(), blind.planEfforts()));
    assertArrayEquals(tampered.observed(), blind.planEfforts());
    assertArrayEquals(new double[][] {tampered.observed()}, blind.scenarioEfforts());
  }
}
