package spsp.data;

import java.nio.file.Path;

/**
 * Where {@code data/} and {@code results/} are. The root is the system property {@code spsp.root},
 * the environment variable {@code SPSP_ROOT} or the working directory.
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

  public static Path dataDir() {
    return root().resolve("data");
  }

  public static Path instancesDir() {
    return dataDir().resolve("instances");
  }

  public static Path originalInstancesDir() {
    return instancesDir().resolve("chicano-2011-figures");
  }

  public static Path tccDir() {
    return dataDir().resolve("tcc-errors");
  }

  /** {@code results/}, the default results folder (gitignored). */
  public static Path resultsDir() {
    return root().resolve("results");
  }

  /** The folder, under a results folder, that {@code spsp analyse} writes to by default. */
  public static final String STUDY_ANALYSIS = "study-analysis";

  public static Path studyAnalysisDir() {
    return resultsDir().resolve(STUDY_ANALYSIS);
  }

  private Repo() {}
}
