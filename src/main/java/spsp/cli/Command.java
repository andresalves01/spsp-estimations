package spsp.cli;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import spsp.planning.ApproachNames;

/**
 * Every command the launcher accepts, each bound to the token that selects it, the runner that
 * performs it, the help that describes it and the options it takes.
 */
public enum Command {
  RUN_ONE(
      "run-one",
      new RunOneCommand(),
      """
      Build the instance of one (benchmark instance, run), plan it with one approach, run
      NSGA-II, judge the final front on the observed durations and store one record in
      <results>/<benchmark>/run-<NN>/<approach>.json.""",
      new Option(
          "benchmark", "NAME", "name in data/instances (e.g. inst20-10-10-5) or a .conf path"),
      new Option("run", "N", "run number (sets the run seed)"),
      new Option("approach", "NAME", "one of " + String.join(", ", ApproachNames.ALL)),
      new Option("evals", "N", "NSGA-II evaluations (default 100000)"),
      new Option("results", "DIR", "results directory (default results/)")),

  RUN_GRID(
      "run-grid",
      new RunGridCommand(),
      """
      Run every (benchmark instance, run, approach) not yet stored, in parallel. Records
      already stored are skipped, successes and "no feasible plan" alike; those that ended in
      an exception are run again. Refuses a results folder holding records with another
      number of evaluations, or records of another schema.""",
      new Option(
          "benchmarks",
          "NAME...",
          "names in data/instances or .conf paths (default: all 18 in data/instances)"),
      new Option("runs", "RUN...", "run numbers or ranges such as 0-29 (default 0-29)"),
      new Option(
          "approaches",
          "NAME...",
          "approaches (default: every one but the oracle, which runs only when named)"),
      new Option("evals", "N", "NSGA-II evaluations (default 100000)"),
      new Option("jobs", "N", "parallel jobs (default: one per core)"),
      new Option("results", "DIR", "results directory (default results/)")),

  SUMMARISE_STUDY(
      "summarise-study",
      new SummariseStudyCommand(),
      """
      Judge every stored run's twelve competitors (base guess x calibration rung) from its
      records alone, without optimising again: met share, promised duration and cost, the gaps
      against the matched constant, the three-factor front and the regret against the oracle.
      Writes study-summary.json in each run folder.""",
      new Option(
          "benchmarks",
          "NAME...",
          "only these benchmark instances (default: every one in the results directory)"),
      new Option("results", "DIR", "results directory (default results/)")),

  ANALYSE(
      "analyse",
      new AnalyseCommand(),
      """
      Write the main study's tables (CSV and LaTeX) and figures (CSV and pgfplots) from the
      stored records and study summaries. Refuses a run without a study summary, or with one
      that no longer matches its records or comes from an older schema.""",
      new Option("results", "DIR", "results directory, with study summaries (default results/)"),
      new Option("out", "DIR", "output directory (default <results>/study-analysis)"),
      new Option(
          "figure-benchmark",
          "NAME",
          "benchmark instance of the run drawn in the one-run figure (with --figure-run;"
              + " default: the first T = 20 run in which every base succeeded and some"
              + " competitor met only part of its promises)"),
      new Option("figure-run", "N", "run drawn in the one-run figure (with --figure-benchmark)")),

  SANITY_CHECK(
      "sanity-check",
      new SanityCheckCommand(),
      """
      Run the deterministic NSGA-II on original Malaga instances and write the 50% attainment
      surface and the best front of each as CSV, with a pgfplots document drawing them on the
      axes of Chicano et al. (2011), Figs. 2-6.""",
      new Option(
          "benchmark",
          "NAME",
          "instance name or .conf path, repeatable (default: the instances of Chicano et al."
              + " 2011 Figs. 2-6 plus one group-2 instance per T)"),
      new Option("runs", "N", "runs per instance (default 31)"),
      new Option("evals", "N", "NSGA-II evaluations (default 100000)"),
      new Option("jobs", "N", "parallel jobs (default 1)"),
      new Option("figures", "DIR", "output directory (default results/sanity/)")),

  ARTICLE_ASSETS(
      "article-assets",
      new ArticleAssetsCommand(),
      """
      Build the article's Portuguese tables and its figure's data from the study's CSVs
      alone, so every number in the article comes from the stored results.""",
      new Option("results", "DIR", "the study's CSVs (default results/study-analysis/)"),
      new Option("out", "DIR", "output directory (default article/generated/)"));

  private static final Map<String, Command> BY_TOKEN =
      Arrays.stream(values())
          .collect(Collectors.toUnmodifiableMap(Command::token, Function.identity()));

  private final String token;
  private final CommandRunner runner;
  private final String help;
  private final List<Option> options;

  Command(
      final String token, final CommandRunner runner, final String help, final Option... options) {
    this.token = token;
    this.runner = runner;
    this.help = help;
    this.options = List.of(options);
  }

  /** The command as typed on the command line. */
  public String token() {
    return token;
  }

  /** What the command does, as one paragraph of prose. */
  String help() {
    return help;
  }

  /** The options it accepts. */
  public List<Option> options() {
    return options;
  }

  /** Parses the tokens after the command's name against its options, then performs it. */
  public void run(final List<String> tokens) throws Exception {
    runner.run(Arguments.parse(options, tokens));
  }

  /** The command selected by {@code token}, or empty if none matches it. */
  public static Optional<Command> parse(final String token) {
    return Optional.ofNullable(BY_TOKEN.get(token));
  }
}
