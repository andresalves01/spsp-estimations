package spsp.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Hypervolume ratios over a run's realised fronts.
 */
class HypervolumeTest {

  // the reference point lies 1/99 beyond the run's worst realised values, after normalising each
  // objective to [0, 1]
  private static final double M = 1 / 99.0;
  private static final double R = 1 + M;
  private static final double TOLERANCE = 1e-12;

  private static final double[][] WHOLE = {{0, 4}, {2, 2}, {4, 0}};
  private static final double[][] MIDDLE = {{2, 2}};
  private static final double[][] NONE = new double[0][];

  private static Map<String, double[][]> fronts(final Object... namesAndFronts) {
    final Map<String, double[][]> fronts = new LinkedHashMap<>();
    for (int i = 0; i < namesAndFronts.length; i += 2) {
      fronts.put((String) namesAndFronts[i], (double[][]) namesAndFronts[i + 1]);
    }
    return fronts;
  }

  @Test
  void anApproachWhoseFrontIsTheUnionGets1AndADominatedOneLess() {
    final Hypervolume result =
        Hypervolume.of(
            fronts("whole", WHOLE, "middle", MIDDLE, "dominated", new double[][] {{3, 3}, {4, 4}}));

    // normalised by the run's min (0, 0) and max (4, 4): whole = (0, 1), (.5, .5), (1, 0),
    // reference point (R, R)
    final double unionVolume = 0.5 * M + 0.5 * (R - 0.5) + M * R;
    assertEquals(1.0, result.ratio().get("whole"), TOLERANCE);
    assertEquals((R - 0.5) * (R - 0.5) / unionVolume, result.ratio().get("middle"), TOLERANCE);
    assertEquals((R - 0.75) * (R - 0.75) / unionVolume, result.ratio().get("dominated"), TOLERANCE);
    assertTrue(result.ratio().get("dominated") < result.ratio().get("middle"));
  }

  @Test
  void approachesThatFoundTheSameSinglePlanAllGet1() {
    final double[][] same = {{100, 30}};

    final Hypervolume result = Hypervolume.of(fronts("a", same, "b", same, "c", same));

    for (final String name : List.of("a", "b", "c")) {
      assertEquals(1.0, result.ratio().get(name), TOLERANCE);
    }
  }

  @Test
  void singlePlanFrontsAtOppositeCornersShareTheVolumeEqually() {
    final Hypervolume result =
        Hypervolume.of(fronts("cheap", new double[][] {{0, 10}}, "fast", new double[][] {{10, 0}}));

    // normalised: (0, 1) and (1, 0); each alone covers R x M, together 2 R M - M^2
    assertEquals(R * M / (2 * R * M - M * M), result.ratio().get("cheap"), TOLERANCE);
    assertEquals(result.ratio().get("cheap"), result.ratio().get("fast"), TOLERANCE);
  }

  @Test
  void aRunWhereEveryApproachFailedHasNoRatios() {
    final Hypervolume result = Hypervolume.of(fronts("a", NONE, "b", NONE));

    assertEquals(Map.of(), result.ratio());
    assertEquals(List.of("a", "b"), result.excluded());
  }

  @Test
  void anApproachThatFailedIsReportedAndTheOthersAreStillCompared() {
    final Hypervolume result =
        Hypervolume.of(fronts("whole", WHOLE, "middle", MIDDLE, "failed", NONE));

    assertEquals(List.of("failed"), result.excluded());
    assertEquals(Set.of("whole", "middle"), result.ratio().keySet());
    final double unionVolume = 0.5 * M + 0.5 * (R - 0.5) + M * R;
    assertEquals(1.0, result.ratio().get("whole"), TOLERANCE);
    assertEquals((R - 0.5) * (R - 0.5) / unionVolume, result.ratio().get("middle"), TOLERANCE);
  }

  /**
   * A measured front is judged against the run's reference without joining it (as the
   * probabilistic extra is): it can exceed 1, and its plans
   * beyond the reference point add nothing.
   */
  @Test
  void aMeasuredFrontIsJudgedAgainstTheReferenceWithoutJoiningIt() {
    final Hypervolume result =
        Hypervolume.of(
            fronts("whole", WHOLE),
            fronts(
                "better", new double[][] {{0, 0}},
                "beyond", new double[][] {{8, 8}},
                "failed", NONE));

    final double unionVolume = 0.5 * M + 0.5 * (R - 0.5) + M * R;
    // whole is still the union: the measured fronts move neither the normalisation nor the union
    assertEquals(1.0, result.ratio().get("whole"), TOLERANCE);
    // (0, 0) normalised is (0, 0): it covers R x R
    assertEquals(R * R / unionVolume, result.ratio().get("better"), TOLERANCE);
    // (8, 8) normalises to (2, 2), beyond the reference point
    assertEquals(0.0, result.ratio().get("beyond"), TOLERANCE);
    assertEquals(List.of("failed"), result.excluded());
  }
}
