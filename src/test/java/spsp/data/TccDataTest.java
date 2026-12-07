package spsp.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The TCC data read from data/tcc-errors/: training and test issues, guesses and analogies. */
class TccDataTest {

  private static TccData data;

  @BeforeAll
  static void load() {
    data = TccData.load();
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

  private static Map<String, Issue> byKey() {
    return Stream.concat(data.training().stream(), data.test().stream())
        .collect(Collectors.toMap(Issue::key, Function.identity()));
  }

  @Test
  void holdsTheTrainingAndTestIssuesWithTheirTypes() {
    assertEquals(697, data.training().size());
    assertEquals(996, data.test().size());
    final Set<String> training =
        data.training().stream().map(Issue::id).collect(Collectors.toSet());
    assertTrue(data.test().stream().noneMatch(issue -> training.contains(issue.id())));
    final Issue zookeeper2141 = byKey().get("ZOOKEEPER-2141");
    // the regression guess is the Início linear estimate (own_with_similarity_before_pressure)
    assertEquals(5.1111807557876805, zookeeper2141.estimate());
    assertEquals(5.0, zookeeper2141.observed());
    assertEquals("Bug", zookeeper2141.issueType());
    assertEquals("zookeeper", zookeeper2141.project());
  }

  @Test
  void theTrainingMedianIsFiveBusinessDaysAsTheTccColumnSays() throws IOException {
    final Set<String> tccColumn =
        Stream.of("similarity-inner-predictions.tsv", "similarity-test-predictions.tsv")
            .flatMap(
                file -> {
                  try {
                    return column(file, "global_median").values().stream();
                  } catch (final IOException e) {
                    throw new IllegalStateException(e);
                  }
                })
            .collect(Collectors.toSet());
    assertEquals(Set.of("5.0"), tccColumn);
    assertEquals(5.0, data.trainingMedian());
  }

  @Test
  void holdsTheAnalogyOfEveryIssueWithTheTrainingMedianWhereMissing() throws IOException {
    // embedding_median_5_inner of the TCC run; missing for 80 training and 82 test issues
    final Map<String, String> raw = column("analogy.tsv", "embedding_median_5_inner");
    assertEquals(697 + 996, raw.size());
    for (final var table : List.of(Map.entry(data.training(), 80), Map.entry(data.test(), 82))) {
      final List<Issue> missing =
          table.getKey().stream().filter(issue -> raw.get(issue.id()).isEmpty()).toList();
      assertEquals(table.getValue(), missing.size());
      assertTrue(missing.stream().allMatch(issue -> issue.analogy() == 5.0));
      assertTrue(table.getKey().stream().allMatch(issue -> issue.analogy() > 0));
    }
    assertEquals(11.0, byKey().get("ZOOKEEPER-2141").analogy());
    assertEquals(3.0, byKey().get("ZOOKEEPER-1029").analogy());
  }

  @Test
  void holdsTheExperienceValuesOfTheStudyIssues() {
    // A09_exec_loc_tot of the 697 + 996 study issues, missing values dropped
    final double[] experience = data.experience();
    assertEquals(1399, experience.length);
    final double[] sorted = experience.clone();
    Arrays.sort(sorted);
    assertEquals(0.0, sorted[0]);
    assertEquals(5926790.0, sorted[sorted.length - 1]);
    assertTrue(Arrays.stream(experience).anyMatch(value -> value == 32952.0)); // ZOOKEEPER-1029
    assertEquals(53624.0, sorted[sorted.length / 2]);
  }
}
