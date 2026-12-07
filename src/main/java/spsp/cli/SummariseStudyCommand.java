package spsp.cli;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import spsp.data.Repo;
import spsp.data.TccData;
import spsp.study.Calibration;
import spsp.study.RecordsStore;
import spsp.study.RunRecord;
import spsp.study.StudyJudging;
import spsp.study.StudySummary;

/**
 * {@code spsp summarise-study [--benchmarks NAME...] [--results DIR]}: the study summary of every
 * run folder with records, from the stored records alone (recomputed, replacing any stored one),
 * then an overview of them.
 */
final class SummariseStudyCommand implements CommandRunner {

  @Override
  public void run(final Arguments arguments) throws Exception {
    final Path results = arguments.path("results").orElse(Repo.resultsDir());
    final RecordsStore store = new RecordsStore(results);
    final List<Path> folders =
        arguments.has("benchmarks")
            ? store.runDirs(arguments.strings("benchmarks"))
            : store.runDirs();
    final Map<String, Map<String, Double>> factors =
        Calibration.factors(TccData.load().training());
    final List<StudySummary> summaries = new ArrayList<>();
    for (final Path folder : folders) {
      final Map<String, RunRecord> records = store.readRun(folder);
      if (records.isEmpty()) {
        continue;
      }
      final StudySummary summary;
      try {
        summary = StudyJudging.summarise(records, factors);
      } catch (final IllegalArgumentException e) {
        // base records of one run that cannot be compared (another schema, seed, evaluations
        // or source project)
        throw new CommandFailedException("summarise-study: " + e.getMessage());
      }
      store.write(summary);
      summaries.add(summary);
    }
    print(summaries, System.out);
    System.out.println(summaries.size() + " study summaries written under " + results);
  }

  /**
   * The factors once, then per competitor its mean met share, median met-share gap and share of
   * runs on the front, then the bases skipped (no record) or failed, with how many runs, and the
   * runs without a regret against the oracle.
   */
  static void print(final List<StudySummary> summaries, final PrintStream out) {
    if (summaries.isEmpty()) {
      return;
    }
    final Map<String, Map<String, Double>> factors = summaries.get(0).factors();
    factors.forEach(
        (base, rungs) -> {
          final List<String> parts = new ArrayList<>();
          rungs.forEach(
              (rung, factor) -> parts.add(String.format(Locale.ROOT, "%s %.3f", rung, factor)));
          out.println(base + ": " + String.join(", ", parts));
        });
    final Set<String> names = new LinkedHashSet<>();
    summaries.forEach(summary -> names.addAll(summary.competitors().keySet()));
    for (final String name : names) {
      final List<StudySummary.Competitor> judged =
          summaries.stream()
              .map(summary -> summary.competitors().get(name))
              .filter(Objects::nonNull)
              .filter(StudySummary.Competitor::isJudged)
              .toList();
      if (judged.isEmpty()) {
        continue;
      }
      final double[] gaps =
          judged.stream()
              .mapToDouble(StudySummary.Competitor::gap)
              .filter(gap -> !Double.isNaN(gap))
              .toArray();
      final String gap =
          gaps.length > 0
              ? String.format(
                  Locale.ROOT,
                  "median met-share gap %+.2f in %d runs",
                  TccData.median(gaps),
                  gaps.length)
              : "no met-share gap";
      out.printf(
          Locale.ROOT,
          "  %s: met %.2f, %s, on the front in %d of %d runs%n",
          name,
          judged.stream().mapToDouble(StudySummary.Competitor::met).average().orElseThrow(),
          gap,
          judged.stream().filter(StudySummary.Competitor::onFront).count(),
          judged.size());
    }
    for (final String base : factors.keySet()) {
      final long skipped =
          summaries.stream().filter(summary -> summary.skipped().containsKey(base)).count();
      final long failed =
          summaries.stream()
              .map(summary -> summary.bases().get(base))
              .filter(Objects::nonNull)
              .filter(status -> RunRecord.FAILED.equals(status.status()))
              .count();
      if (skipped > 0 || failed > 0) {
        out.printf(
            Locale.ROOT,
            "  %s: skipped in %d runs (no %s record), failed in %d runs%n",
            base,
            skipped,
            base,
            failed);
      }
    }
    final List<String> reasons =
        summaries.stream()
            .map(summary -> summary.oracle().skipped())
            .filter(Objects::nonNull)
            .toList();
    if (!reasons.isEmpty()) {
      out.printf(
          Locale.ROOT,
          "  regret against the oracle skipped in %d of %d runs (%s)%n",
          reasons.size(),
          summaries.size(),
          String.join("; ", new TreeSet<>(reasons)));
    }
  }
}
