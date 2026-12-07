package spsp.instance;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import spsp.data.Benchmark;
import spsp.data.Benchmarks;

/** The instance's own structure, against the reference instances (Python's values). */
class InstanceTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "small-inst10-5-10-5-run0",
        "medium-inst20-10-10-5-run1",
        "large-inst30-15-10-7-run2",
        "overwork-inst30-5-10-5-run3"
      })
  void ordersTheTasksAsThePythonInstanceDid(final String name) throws IOException {
    final JsonNode reference;
    try (InputStream in =
        InstanceTest.class.getResourceAsStream("/reference/instances/" + name + ".json")) {
      reference = new ObjectMapper().readTree(in);
    }
    final Benchmark benchmark = Benchmarks.load(reference.get("benchmark").asText());
    final int[][] predecessors =
        StreamSupport.stream(reference.get("predecessors").spliterator(), false)
            .map(row -> StreamSupport.stream(row.spliterator(), false).mapToInt(JsonNode::asInt))
            .map(IntStream::toArray)
            .toArray(int[][]::new);

    final Instance instance = Instance.of(benchmark);

    assertArrayEquals(predecessors, instance.predecessors());
    assertArrayEquals(
        StreamSupport.stream(reference.get("topological_order").spliterator(), false)
            .mapToInt(JsonNode::asInt)
            .toArray(),
        instance.topologicalOrder());
  }

  @Test
  void refusesACycle() {
    final int[][] predecessors = {{1}, {0}};
    final boolean[][] requiredSkills = {{true}, {true}};
    final boolean[][] employeeSkills = {{true}};
    final double[] salaries = {1.0};
    assertThrows(
        IllegalArgumentException.class,
        () -> new Instance("cycle", predecessors, requiredSkills, employeeSkills, salaries));
  }
}
