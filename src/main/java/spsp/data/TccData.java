package spsp.data;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The TCC's tables in {@code data/tcc-errors/}: the training and test issues and the experience
 * pool. Plain values, no modelling logic.
 *
 * <p>The training issues (the TCC's inner validation set, {@code
 * similarity-inner-predictions.tsv}) are what the approaches and the calibration factors learn
 * from. The test issues (the temporal test set, {@code similarity-test-predictions.tsv}) are bound
 * to the tasks of an instance. Each issue gets its type from {@code issue-types.tsv} and its
 * analogy from {@code analogy.tsv}; a missing analogy becomes the training median, as in the TCC.
 *
 * @param training the 697 training issues, in file order
 * @param test the 996 test issues, in file order
 * @param experience the executor's total lines of code at issue start, one per study issue whose
 *     value is known (1,399, {@code experience.tsv}): the pool employees' experience is drawn from
 */
public record TccData(List<Issue> training, List<Issue> test, double[] experience) {

  static final String TRAINING_FILE = "similarity-inner-predictions.tsv";
  static final String TEST_FILE = "similarity-test-predictions.tsv";
  static final String TYPES_FILE = "issue-types.tsv";
  static final String ANALOGY_FILE = "analogy.tsv";
  static final String EXPERIENCE_FILE = "experience.tsv";
  static final String ESTIMATE_COLUMN = "own_with_similarity_before_pressure";
  static final String ANALOGY_COLUMN = "embedding_median_5_inner";
  static final String OBSERVED_COLUMN = "observed_business_days";
  static final String EXPERIENCE_COLUMN = "A09_exec_loc_tot";

  public TccData {
    training = List.copyOf(training);
    test = List.copyOf(test);
  }

  /** Reads {@code data/tcc-errors/} of the repo. */
  public static TccData load() {
    return load(Repo.tccDir());
  }

  /** Reads the TCC tables in {@code directory}. */
  public static TccData load(final Path directory) {
    final Map<String, String> types = column(read(directory.resolve(TYPES_FILE)), "issue_type");
    final Map<String, String> analogies =
        column(read(directory.resolve(ANALOGY_FILE)), ANALOGY_COLUMN);
    final List<Map<String, String>> trainingRows = read(directory.resolve(TRAINING_FILE));
    final double fallback =
        median(trainingRows.stream().mapToDouble(row -> number(row, OBSERVED_COLUMN)).toArray());
    final List<Issue> training = issues(TRAINING_FILE, trainingRows, types, analogies, fallback);
    final List<Issue> test =
        issues(TEST_FILE, read(directory.resolve(TEST_FILE)), types, analogies, fallback);
    final double[] experience =
        read(directory.resolve(EXPERIENCE_FILE)).stream()
            .mapToDouble(row -> number(row, EXPERIENCE_COLUMN))
            .toArray();
    if (Arrays.stream(experience).anyMatch(value -> !(value >= 0))) {
      throw new IllegalArgumentException(
          EXPERIENCE_FILE + ": experience values must be present and non-negative");
    }
    return new TccData(training, test, experience);
  }

  /**
   * The median observed duration of the training issues, in business days: the TCC's global
   * median, the constant base guess and the analogy's fallback (5 on the repo's data).
   */
  public double trainingMedian() {
    return median(training.stream().mapToDouble(Issue::observed).toArray());
  }

  /** The usual median: the middle value, or the mean of the two middle ones. */
  public static double median(final double[] values) {
    if (values.length == 0) {
      return Double.NaN;
    }
    final double[] sorted = values.clone();
    Arrays.sort(sorted);
    final int middle = sorted.length / 2;
    return sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
  }

  private static List<Issue> issues(
      final String file,
      final List<Map<String, String>> rows,
      final Map<String, String> types,
      final Map<String, String> analogies,
      final double fallback) {
    final List<Issue> issues = new ArrayList<>(rows.size());
    for (final Map<String, String> row : rows) {
      final String id = row.get("id");
      final String type = types.get(id);
      if (type == null || type.isEmpty()) {
        throw new IllegalArgumentException(
            file + ": issue " + id + " has no type in " + TYPES_FILE);
      }
      final String analogy = analogies.get(id);
      if (analogy == null) {
        throw new IllegalArgumentException(
            file + ": issue " + id + " missing from " + ANALOGY_FILE);
      }
      issues.add(
          new Issue(
              id,
              row.get("key"),
              row.get("project"),
              type,
              number(row, ESTIMATE_COLUMN),
              analogy.isEmpty() ? fallback : Double.parseDouble(analogy),
              number(row, OBSERVED_COLUMN)));
    }
    return issues;
  }

  private static Map<String, String> column(
      final List<Map<String, String>> rows, final String name) {
    final Map<String, String> column = new HashMap<>();
    for (final Map<String, String> row : rows) {
      if (column.put(row.get("id"), row.get(name)) != null) {
        throw new IllegalArgumentException("issue " + row.get("id") + " is listed twice");
      }
    }
    return column;
  }

  private static double number(final Map<String, String> row, final String name) {
    final String value = row.get(name);
    if (value == null || value.isEmpty()) {
      throw new IllegalArgumentException("issue " + row.get("id") + " has no " + name);
    }
    return Double.parseDouble(value);
  }

  /** A TSV with a header row, as one map per row from column name to field. */
  private static List<Map<String, String>> read(final Path file) {
    final List<String> lines;
    try {
      lines = Files.readAllLines(file, StandardCharsets.UTF_8);
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
    final String[] header = lines.get(0).split("\t", -1);
    final List<Map<String, String>> rows = new ArrayList<>(lines.size() - 1);
    for (final String line : lines.subList(1, lines.size())) {
      if (line.isEmpty()) {
        continue;
      }
      final String[] fields = line.split("\t", -1);
      final Map<String, String> row = new HashMap<>();
      for (int i = 0; i < header.length; i++) {
        row.put(header[i], i < fields.length ? fields[i] : "");
      }
      rows.add(row);
    }
    return rows;
  }
}
