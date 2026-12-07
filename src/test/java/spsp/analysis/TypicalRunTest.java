package spsp.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static spsp.analysis.StudyFixture.front;
import static spsp.analysis.StudyFixture.points;
import static spsp.analysis.StudyFixture.same;
import static spsp.analysis.StudyFixture.writeRun;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import spsp.study.RecordsStore;
import spsp.study.StudySummary;

/**
 * The run the article draws. Every base promises (10, 10) on one plan at factor 1 and realises
 * (10, d), so the constant's realised / promised duration at the mean rung is d / (10 x the mean
 * factor); the oracle realises (8, 8).
 */
class TypicalRunTest {

  @TempDir Path results;

  private RecordsStore store;

  private void runs(
      final String benchmark,
      final Map<String, Map<String, Double>> factors,
      final double... durations) {
    store = new RecordsStore(results);
    for (int run = 0; run < durations.length; run++) {
      final Map<String, StudyFixture.Plans> fronts = new LinkedHashMap<>();
      for (final String approach : StudySummary.BASES.values()) {
        fronts.put(approach, front(points(10, 10), points(10, durations[run])));
      }
      fronts.put("oracle", front(same(8), same(8)));
      writeRun(store, benchmark, run, fronts, factors);
    }
  }

  private Optional<StudyRows.RunKey> chosen() {
    return TypicalRun.choose(StudyRows.collect(store));
  }

  @Test
  void theRunWhoseRatioIsClosestToTheMedianOfTheInstancesRunsIsDrawn() {
    // Ratios 0.6, 1.4 and 1.05: the median is 1.05, run 2's.
    runs("inst20-5-10-5", StudyFixture.FACTORS, 6, 14, 10.5);
    assertEquals(Optional.of(new StudyRows.RunKey("inst20-5-10-5", 2)), chosen());
  }

  @Test
  void theTwoMiddleRunsAreEquallyCloseAndTheLowerOneIsDrawn() {
    // Ratios 0.6, 0.9, 1.1 and 1.4: the median is 1.0, and runs 1 and 2 are 0.1 from it.
    runs("inst20-5-10-5", StudyFixture.FACTORS, 6, 9, 11, 14);
    assertEquals(Optional.of(new StudyRows.RunKey("inst20-5-10-5", 1)), chosen());
  }

  @Test
  void theInstanceIsTheFirstWithTwentyTasksElseTheFirst() {
    runs("inst10-5-10-5", StudyFixture.FACTORS, 10);
    assertEquals("inst10-5-10-5", chosen().orElseThrow().benchmark());
    runs("inst30-5-10-5", StudyFixture.FACTORS, 10);
    runs("inst20-5-10-7", StudyFixture.FACTORS, 10);
    runs("inst20-10-10-5", StudyFixture.FACTORS, 10);
    assertEquals("inst20-10-10-5", chosen().orElseThrow().benchmark());
  }

  @Test
  void theCsvHoldsTheConstantsPromisesAtTheMeanRungItsRealisedOutcomesAndTheOracle() {
    final Map<String, Map<String, Double>> factors = new LinkedHashMap<>();
    StudyFixture.FACTORS.forEach((base, rungs) -> factors.put(base, new LinkedHashMap<>(rungs)));
    factors.get("constant").put("mean", 1.25);
    runs("inst20-5-10-5", factors, 12);
    final StudyRows rows = StudyRows.collect(store);
    final Table table = TypicalRun.table(store, rows);
    assertEquals(TypicalRun.COLUMNS, table.columns());
    assertEquals(List.of("promised", "realised", "oracle"), table.column("series"));
    final Table.Row promised = table.row("series", "promised");
    assertEquals(12.5, promised.number("cost"), 1e-12);
    assertEquals(12.5, promised.number("duration"), 1e-12);
    assertEquals(1.25, promised.number("factor"), 1e-12);
    assertEquals("p", promised.text("source_project"));
    assertEquals(12.0, table.row("series", "realised").number("duration"), 1e-12);
    assertEquals(8.0, table.row("series", "oracle").number("cost"), 1e-12);
  }
}
