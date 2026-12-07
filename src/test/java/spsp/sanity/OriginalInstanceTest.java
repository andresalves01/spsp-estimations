package spsp.sanity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import spsp.data.Benchmarks;
import spsp.study.RunRecord;

/**
 * The original Malaga instance of the sanity check against Chicano et al. (2011).
 */
class OriginalInstanceTest {

  /** The .conf file as a plain key to value map, read independently of spsp.data. */
  private static Map<String, String> readConf(final String name) throws IOException {
    final Map<String, String> pairs = new HashMap<>();
    for (final String line : Files.readAllLines(Path.of("data/instances", name + ".conf"))) {
      if (line.contains("=") && !line.startsWith("#")) {
        final String[] parts = line.split("=", 2);
        pairs.put(parts[0].trim(), parts[1].trim());
      }
    }
    return pairs;
  }

  @ParameterizedTest
  @ValueSource(strings = {"inst10-5-10-7", "inst30-15-10-5"})
  void plansWithMalagaEffortsAndPaysMalagaSalaries(final String name) throws IOException {
    final Map<String, String> conf = readConf(name);
    final double[] efforts = new double[Integer.parseInt(conf.get("task.number"))];
    for (int j = 0; j < efforts.length; j++) {
      efforts[j] = Double.parseDouble(conf.get("task." + j + ".cost"));
    }
    final double[] salaries = new double[Integer.parseInt(conf.get("employee.number"))];
    for (int i = 0; i < salaries.length; i++) {
      salaries[i] = Double.parseDouble(conf.get("employee." + i + ".salary"));
    }

    final OriginalInstance original = OriginalInstance.of(Benchmarks.load(name));

    assertArrayEquals(efforts, original.planning().planEfforts());
    assertArrayEquals(new double[][] {efforts}, original.planning().scenarioEfforts());
    assertEquals(RunRecord.PROMISE_PLAN, original.planning().promise());
    assertArrayEquals(salaries, original.instance().salaries());
    assertTrue(original.instance().issues().isEmpty());
    assertEquals(name, original.instance().benchmark());
  }
}
