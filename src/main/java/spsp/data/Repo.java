package spsp.data;

import java.nio.file.Path;

/**
 * Where the repo's folders are: {@code data/} and {@code results/}.
 *
 * <p>The root is the system property {@code spsp.root}, else the environment variable {@code
 * SPSP_ROOT}, else the working directory. The launcher is meant to be run from the repo root, and
 * the Gradle tests run there too. Nothing is read from outside the repo.
 */
public final class Repo {

  /** The repo root. */
  public static Path root() {
    final String property = System.getProperty("spsp.root");
    if (property != null && !property.isBlank()) {
      return Path.of(property);
    }
    final String variable = System.getenv("SPSP_ROOT");
    if (variable != null && !variable.isBlank()) {
      return Path.of(variable);
    }
    return Path.of("").toAbsolutePath();
  }

  /** {@code data/}: the Málaga instances and the TCC tables. */
  public static Path dataDir() {
    return root().resolve("data");
  }

  /** {@code data/instances/}: the 18 group-2 benchmark instances. */
  public static Path instancesDir() {
    return dataDir().resolve("instances");
  }

  /** {@code data/instances/chicano-2011-figures/}: the original group-1 instances. */
  public static Path originalInstancesDir() {
    return instancesDir().resolve("chicano-2011-figures");
  }

  /** {@code data/tcc-errors/}: the TCC's issues, guesses, analogies, types and experience. */
  public static Path tccDir() {
    return dataDir().resolve("tcc-errors");
  }

  /** {@code results/}, the default results folder (gitignored). */
  public static Path resultsDir() {
    return root().resolve("results");
  }

  /** The folder, under a results folder, that {@code spsp analyse} writes to by default. */
  public static final String STUDY_ANALYSIS = "study-analysis";

  /** {@code results/study-analysis/}: the study's tables and figures (gitignored). */
  public static Path studyAnalysisDir() {
    return resultsDir().resolve(STUDY_ANALYSIS);
  }

  private Repo() {}
}
