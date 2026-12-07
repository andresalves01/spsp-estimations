package spsp.study;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RecordsStoreTest {

  @TempDir Path results;

  private static String resource(final String name) throws IOException {
    try (InputStream in = RecordsStoreTest.class.getResourceAsStream("/python-records/" + name)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  /** The Python oracle record, moved to another (benchmark, run, approach). */
  private static RunRecord record(final String benchmark, final int run, final String approach)
      throws IOException {
    final RunRecord r = Json.readRecord(resource("oracle.json"));
    return new RunRecord(
        RunRecord.SCHEMA, benchmark, run, approach, r.status(), r.reason(), r.seeds(), r.nEvals(),
        r.timing(), r.codeVersion(), r.createdAt(), r.instance(), r.planning(), r.objectives(),
        r.front(), r.coverage(), r.error());
  }

  @Test
  void aRunFolderIsNamedWithAsciiDigitsWhateverTheDefaultLocale() {
    final Locale before = Locale.getDefault(Locale.Category.FORMAT);
    Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("th-TH-u-nu-thai"));
    try {
      assertEquals(
          results.resolve("inst10-5-10-5").resolve("run-03"),
          new RecordsStore(results).runDir("inst10-5-10-5", 3));
    } finally {
      Locale.setDefault(Locale.Category.FORMAT, before);
    }
  }

  @Test
  void recordsLiveInOneFolderPerRun() {
    final RecordsStore store = new RecordsStore(results);
    assertEquals(results.resolve("inst10-5-10-5/run-03"), store.runDir("inst10-5-10-5", 3));
    assertEquals(
        results.resolve("inst10-5-10-5/run-03/oracle.json"),
        store.recordPath("inst10-5-10-5", 3, "oracle"));
    assertEquals(
        results.resolve("inst30-15-10-7/run-29/study-summary.json"),
        store.studySummaryPath("inst30-15-10-7", 29));
  }

  @Test
  void aWrittenRecordReadsBackFromItsPath() throws IOException {
    final RecordsStore store = new RecordsStore(results);
    final Path path = store.write(record("inst10-5-10-5", 3, "regression"));
    assertEquals(store.recordPath("inst10-5-10-5", 3, "regression"), path);
    final RunRecord read = store.read(path);
    assertEquals("regression", read.approach());
    assertArrayEquals(
        record("inst10-5-10-5", 3, "regression").front().planLevels(), read.front().planLevels());
    try (var files = Files.list(path.getParent())) {
      assertEquals(List.of(path), files.toList()); // no temporary file left behind
    }
  }

  @Test
  void aRunsRecordsSkipTheSummariesAndTemporaryFiles() throws IOException {
    final RecordsStore store = new RecordsStore(results);
    store.write(record("inst10-5-10-5", 0, "regression"));
    store.write(record("inst10-5-10-5", 0, "constant"));
    final Path runDir = store.runDir("inst10-5-10-5", 0);
    Files.writeString(runDir.resolve("study-summary.json"), resource("study-summary.json"));
    Files.writeString(runDir.resolve("run-summary.json"), "{\"legacy\": true}");
    Files.writeString(runDir.resolve("analogy.json.tmp"), "{half a rec");
    final Map<String, RunRecord> records = store.readRun(runDir);
    assertEquals(List.of("constant", "regression"), List.copyOf(records.keySet()));
    assertEquals("constant", records.get("constant").approach());
  }

  @Test
  void runFoldersAreListedInOrderAndFilteredByBenchmarkInstance() throws IOException {
    final RecordsStore store = new RecordsStore(results);
    store.write(record("inst20-10-10-5", 1, "constant"));
    store.write(record("inst10-5-10-5", 10, "constant"));
    store.write(record("inst10-5-10-5", 2, "constant"));
    Files.createDirectories(results.resolve("study-analysis"));
    assertEquals(
        List.of(
            store.runDir("inst10-5-10-5", 2),
            store.runDir("inst10-5-10-5", 10),
            store.runDir("inst20-10-10-5", 1)),
        store.runDirs());
    assertEquals(
        List.of(store.runDir("inst20-10-10-5", 1)),
        store.runDirs(List.of("data/instances/inst20-10-10-5.conf")));
    assertEquals(List.of(), new RecordsStore(results.resolve("missing")).runDirs());
  }

  @Test
  void aStudySummaryIsStoredNextToItsRunsRecords() throws IOException {
    final RecordsStore store = new RecordsStore(results);
    final StudySummary summary = Json.readStudySummary(resource("study-summary.json"));
    assertEquals(Optional.empty(), store.readStudySummary(store.runDir("inst10-5-10-5", 3)));
    final Path path = store.write(summary);
    assertEquals(store.studySummaryPath("inst10-5-10-5", 3), path);
    final StudySummary read =
        store.readStudySummary(store.runDir("inst10-5-10-5", 3)).orElseThrow();
    assertEquals(summary.competitors(), read.competitors());
    assertTrue(store.readRun(store.runDir("inst10-5-10-5", 3)).isEmpty());
    assertFalse(Files.exists(path.resolveSibling("study-summary.json.tmp")));
  }
}
