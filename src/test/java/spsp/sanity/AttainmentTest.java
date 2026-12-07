package spsp.sanity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The 50% attainment surface of several runs (Knowles 2005). */
class AttainmentTest {

  @Test
  void boundsWhatHalfOfTheRunsReachAndFailedRunsReachNothing() {
    final List<double[][]> runs =
        List.of(new double[][] {{1, 10}, {3, 5}}, new double[][] {{2, 8}}, new double[0][]);

    // 2 of 3 runs needed: at cost 1 only one run has a plan, at cost 2 the runs reach 10 and 8,
    // at cost 3 they reach 5 and 8.
    assertArrayEquals(new double[][] {{2, 10}, {3, 8}}, Attainment.surface(runs, 0.5));
  }
}
