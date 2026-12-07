package spsp.study;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunRecordJsonTest {

  private static String resource(final String name) throws IOException {
    try (InputStream in = RunRecordJsonTest.class.getResourceAsStream("/python-records/" + name)) {
      return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    }
  }

  /** A record written by the Python grid (front cut to two plans): today's structure. */
  @Test
  void readsAPythonRecordAndWritesTheSameJson() throws IOException {
    final String python = resource("oracle.json");
    final RunRecord record = Json.readRecord(python);
    assertEquals("inst10-5-10-5", record.benchmark());
    assertEquals(3, record.run());
    assertEquals("oracle", record.approach());
    assertEquals(3451572994L, record.seeds().run());
    assertEquals(725393538L, record.seeds().approach());
    assertEquals(100000, record.nEvals().requested());
    assertEquals(10, record.instance().nTasks());
    assertEquals(0, record.instance().issues().get(0).task());
    assertEquals("plan", record.planning().promise());
    assertEquals(1, record.planning().scenarioEfforts().length);
    assertEquals(2, record.front().size());
    assertEquals(5, record.front().planLevels()[0].length);
    assertEquals(10, record.front().planLevels()[0][0].length);
    assertEquals(1.0, record.coverage().cost());
    assertTrue(record.isOk());
    assertFalse(record.endedInException());

    final ObjectMapper plain = new ObjectMapper();
    final JsonNode expected = plain.readTree(python);
    final JsonNode written = plain.readTree(Json.write(record));
    assertEquals(expected, written);
  }

  private static RunRecord handMade(final double optimisationSeconds, final double cost) {
    final int[][][] levels = {{{0, 7, 3}, {1, 2, 0}}};
    return new RunRecord(
        RunRecord.SCHEMA,
        "inst10-5-10-5",
        4,
        "regression",
        RunRecord.OK,
        null,
        new RunRecord.RunSeeds(Seeds.runSeed("inst10-5-10-5", 4), 7L),
        new RunRecord.Evaluations(2000, 2000),
        new RunRecord.Timing(optimisationSeconds, 1.5),
        "abc123",
        "2026-11-28T12:00:00+00:00",
        new RunRecord.InstanceSummary(
            3,
            2,
            "zookeeper",
            List.of(
                new RunRecord.BoundIssue(
                    0, "id0", "ZOOKEEPER-1", "zookeeper", "Bug", 4.5, 5.0, 6.0)),
            new double[] {10.0, 20.0},
            new double[] {1000.0, 2000.0}),
        new RunRecord.Planning(
            RunRecord.PROMISE_PLAN, new double[] {4.5, 1, 2}, new double[][] {{4.5, 1, 2}}),
        RunRecord.OBJECTIVES,
        new RunRecord.Front(
            1,
            levels,
            new double[][] {{cost, 12.0}},
            new double[][] {{110.0, Double.NaN}},
            new double[][] {{1.1, Double.POSITIVE_INFINITY}}),
        new RunRecord.Coverage(Double.NaN, 1.0),
        null);
  }

  @Test
  void writeThenReadGivesTheSameValues() {
    final RunRecord record = handMade(1.25, 100.0);
    final RunRecord read = Json.readRecord(Json.write(record));
    assertEquals(RunRecord.SCHEMA, read.schema());
    assertEquals(record.seeds(), read.seeds());
    assertEquals(record.nEvals(), read.nEvals());
    assertEquals(record.timing(), read.timing());
    assertEquals(record.instance().issues(), read.instance().issues());
    assertArrayEquals(record.instance().salaries(), read.instance().salaries());
    assertArrayEquals(record.planning().scenarioEfforts(), read.planning().scenarioEfforts());
    assertArrayEquals(record.front().planLevels(), read.front().planLevels());
    assertArrayEquals(record.front().promises(), read.front().promises());
    assertEquals(List.of("cost", "duration"), read.objectives());
    assertNull(read.error());
  }

  @Test
  void nanAndInfinityAreWrittenAsNullAndReadAsNan() throws IOException {
    final RunRecord record = handMade(Double.NaN, Double.NEGATIVE_INFINITY);
    final JsonNode tree = new ObjectMapper().readTree(Json.write(record));
    assertTrue(tree.at("/timing/optimisation_s").isNull());
    assertTrue(tree.at("/coverage/cost").isNull());
    assertTrue(tree.at("/front/promises/0/0").isNull());
    assertTrue(tree.at("/front/realised/0/1").isNull());
    assertTrue(tree.at("/front/ratio/0/1").isNull());
    final RunRecord read = Json.readRecord(Json.write(record));
    assertTrue(Double.isNaN(read.timing().optimisationS()));
    assertTrue(Double.isNaN(read.coverage().cost()));
    assertTrue(Double.isNaN(read.front().promises()[0][0]));
    assertTrue(Double.isNaN(read.front().ratio()[0][1]));
  }

  @Test
  void plansAreStoredAsIntegerLevels() throws IOException {
    final JsonNode levels =
        new ObjectMapper().readTree(Json.write(handMade(1, 1))).at("/front/plan_levels/0/0");
    assertTrue(levels.get(1).isInt());
    assertEquals(7, levels.get(1).intValue());
    // level 7 is full dedication, level 3 is 3/7
    final double[][] dedications = handMade(1, 1).front().dedications(0);
    assertEquals(1.0, dedications[0][1]);
    assertEquals(3.0 / 7, dedications[0][2]);
    assertArrayEquals(
        new int[][] {{0, 7, 3}, {1, 2, 0}},
        RunRecord.Front.levelsOf(new double[][] {{0.0, 0.99, 0.43}, {0.15, 2.0 / 7, 0.07}}));
  }

  @Test
  void aFailedRecordKeepsItsErrorAndAnEmptyFront() {
    final RunRecord failed =
        new RunRecord(
            RunRecord.SCHEMA,
            "inst10-5-10-5",
            0,
            "oracle",
            RunRecord.FAILED,
            "IllegalStateException: boom",
            new RunRecord.RunSeeds(1, 2),
            new RunRecord.Evaluations(2000, 0),
            new RunRecord.Timing(Double.NaN, 0.1),
            "unknown",
            "2026-11-28T12:00:00+00:00",
            RunRecord.InstanceSummary.empty(),
            null,
            RunRecord.OBJECTIVES,
            RunRecord.Front.empty(),
            RunRecord.Coverage.unknown(),
            new RunRecord.Failure("IllegalStateException", "boom", "at x\nat y"));
    final RunRecord read = Json.readRecord(Json.write(failed));
    assertFalse(read.isOk());
    assertTrue(read.endedInException());
    assertEquals("boom", read.error().message());
    assertEquals(0, read.front().size());
    assertNull(read.planning());
  }
}
