package spsp.study;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;

/**
 * Expected values computed by the Python {@code spsp.runner.derive_seed}, run_seed and
 * approach_seed.
 */
class SeedsTest {

  @Test
  void derivesTheSameSeedAsPythonFromAnyParts() {
    assertEquals(310482890L, Seeds.derive("a"));
    assertEquals(1120186595L, Seeds.derive());
  }

  @Test
  void theRunSeedDependsOnTheBenchmarkInstanceAndTheRun() {
    assertEquals(2743742835L, Seeds.runSeed("inst10-5-10-5", 0));
    assertEquals(3967360306L, Seeds.runSeed("inst30-15-10-5", 16));
    assertEquals(2271776807L, Seeds.runSeed("inst20-10-10-7", 29));
  }

  @Test
  void theApproachSeedDependsOnTheRunSeedAndTheApproach() {
    assertEquals(2283299618L, Seeds.approachSeed(2743742835L, "constant"));
    assertEquals(3617424878L, Seeds.approachSeed(2743742835L, "regression"));
    assertEquals(4025385576L, Seeds.approachSeed(3967360306L, "oracle"));
    assertEquals(1928101809L, Seeds.approachSeed(2271776807L, "oracle"));
    // the seed stored in a record of the earlier Python implementation (inst30-15-10-5, run 16)
    assertEquals(2414677417L, Seeds.approachSeed(3967360306L, "guided-guess"));
  }

  /** Every seed of the reference export, written by the Python derive_seed. */
  @Test
  void derivesEverySeedOfThePythonReferenceExport() throws IOException {
    final JsonNode cases;
    try (InputStream in = SeedsTest.class.getResourceAsStream("/reference/seeds.json")) {
      cases = new ObjectMapper().readTree(in);
    }
    assertEquals(11, cases.size());
    for (final JsonNode seed : cases) {
      final JsonNode parts = seed.get("parts");
      final long expected = seed.get("seed").asLong();
      if (parts.get(0).asText().equals("run")) {
        final long derived = Seeds.runSeed(parts.get(1).asText(), parts.get(2).asInt());
        assertEquals(expected, derived, parts.toString());
      } else {
        final long derived = Seeds.approachSeed(parts.get(1).asLong(), parts.get(2).asText());
        assertEquals(expected, derived, parts.toString());
      }
    }
  }
}
