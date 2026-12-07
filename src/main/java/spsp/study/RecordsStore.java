package spsp.study;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The stored records and study summaries of one results folder.
 *
 * <p>Layout: {@code <results>/<benchmark>/run-<NN>/<approach>.json}, one record per (benchmark
 * instance, run, approach), plus that run's {@value #STUDY_SUMMARY}. Older run folders may still
 * hold an earlier version's {@value #RUN_SUMMARY}. Neither summary is a record, and
 * neither is a temporary file ({@code *.json.tmp}): every file is written to a temporary file and
 * then renamed, so an interrupted run never leaves half a record.
 */
public final class RecordsStore {

  /** The per-run summary of the main study; not a record. */
  public static final String STUDY_SUMMARY = "study-summary.json";

  /** Left in older run folders by an earlier version; not a record either. */
  public static final String RUN_SUMMARY = "run-summary.json";

  private static final Set<String> NOT_RECORDS = Set.of(STUDY_SUMMARY, RUN_SUMMARY);
  private static final String RUN_PREFIX = "run-";

  private final Path resultsDir;

  public RecordsStore(final Path resultsDir) {
    this.resultsDir = resultsDir;
  }

  /** The results folder. */
  public Path resultsDir() {
    return resultsDir;
  }

  /** The folder of one run: its approaches' records and its study summary. */
  public Path runDir(final String benchmark, final int run) {
    return resultsDir
        .resolve(benchmark)
        .resolve(String.format(Locale.ROOT, "%s%02d", RUN_PREFIX, run));
  }

  public Path recordPath(final String benchmark, final int run, final String approach) {
    return runDir(benchmark, run).resolve(approach + ".json");
  }

  public Path studySummaryPath(final String benchmark, final int run) {
    return runDir(benchmark, run).resolve(STUDY_SUMMARY);
  }

  /** Stores the record at its path, replacing any record there; returns the path. */
  public Path write(final RunRecord record) {
    return writeAtomically(
        recordPath(record.benchmark(), record.run(), record.approach()), Json.write(record));
  }

  /** Stores the study summary in its run's folder, replacing any there; returns the path. */
  public Path write(final StudySummary summary) {
    return writeAtomically(
        studySummaryPath(summary.benchmark(), summary.run()), Json.write(summary));
  }

  /** The record stored at {@code path}. */
  public RunRecord read(final Path path) {
    return Json.readRecord(readString(path));
  }

  /**
   * The records of one run folder, by approach, in file-name order. The summaries and temporary
   * files share the folder but are not records.
   */
  public Map<String, RunRecord> readRun(final Path runDir) {
    final Map<String, RunRecord> records = new LinkedHashMap<>();
    for (final Path path : recordFiles(runDir)) {
      final RunRecord record = read(path);
      records.put(record.approach(), record);
    }
    return records;
  }

  /** The record files of one run folder, in file-name order (none when it does not exist). */
  List<Path> recordFiles(final Path runDir) {
    return list(runDir).stream()
        .filter(Files::isRegularFile)
        .filter(path -> path.getFileName().toString().endsWith(".json"))
        .filter(path -> !NOT_RECORDS.contains(path.getFileName().toString()))
        .toList();
  }

  /** The study summary of a run folder, if it has one. */
  public Optional<StudySummary> readStudySummary(final Path runDir) {
    final Path path = runDir.resolve(STUDY_SUMMARY);
    return Files.isRegularFile(path)
        ? Optional.of(Json.readStudySummary(readString(path)))
        : Optional.empty();
  }

  /** Every run folder, in path order (none when the results folder does not exist). */
  public List<Path> runDirs() {
    return list(resultsDir).stream()
        .filter(Files::isDirectory)
        .flatMap(benchmark -> list(benchmark).stream())
        .filter(Files::isDirectory)
        .filter(path -> path.getFileName().toString().startsWith(RUN_PREFIX))
        .sorted()
        .toList();
  }

  /**
   * The run folders of some benchmark instances, each given by name or by {@code .conf} path (as
   * on the command line).
   */
  public List<Path> runDirs(final Collection<String> benchmarks) {
    final Set<String> names =
        benchmarks.stream().map(RecordsStore::benchmarkName).collect(Collectors.toSet());
    return runDirs().stream()
        .filter(path -> names.contains(path.getParent().getFileName().toString()))
        .toList();
  }

  /** The name of a benchmark instance given by name or by {@code .conf} path. */
  static String benchmarkName(final String benchmark) {
    final String file = Path.of(benchmark).getFileName().toString();
    final int dot = file.lastIndexOf('.');
    return dot > 0 ? file.substring(0, dot) : file;
  }

  private static Path writeAtomically(final Path path, final String json) {
    try {
      Files.createDirectories(path.getParent());
      final Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
      Files.writeString(temporary, json + "\n", StandardCharsets.UTF_8);
      Files.move(
          temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      return path;
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String readString(final Path path) {
    try {
      return Files.readString(path, StandardCharsets.UTF_8);
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<Path> list(final Path folder) {
    if (!Files.isDirectory(folder)) {
      return List.of();
    }
    try (Stream<Path> paths = Files.list(folder)) {
      return paths.sorted().toList();
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
