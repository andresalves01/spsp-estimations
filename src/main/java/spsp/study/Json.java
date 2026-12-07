package spsp.study;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import spsp.study.RunRecord.BoundIssue;
import spsp.study.RunRecord.Coverage;
import spsp.study.RunRecord.Evaluations;
import spsp.study.RunRecord.Failure;
import spsp.study.RunRecord.Front;
import spsp.study.RunRecord.InstanceSummary;
import spsp.study.RunRecord.Planning;
import spsp.study.RunRecord.RunSeeds;
import spsp.study.RunRecord.Timing;
import spsp.study.StudySummary.BaseStatus;
import spsp.study.StudySummary.Competitor;
import spsp.study.StudySummary.Oracle;
import spsp.study.StudySummary.Pair;
import spsp.study.StudySummary.Regret;

/**
 * Records and study summaries as JSON.
 *
 * <p>The mapping is written out field by field on Jackson's tree model, so the JSON names stay
 * visible and no annotation decides them. A NaN or infinite double is written as null, so the file
 * is strict JSON, and a null is read back as NaN. Plans are integer levels. The output is compact,
 * one line, with no space after the separators.
 */
public final class Json {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

  // --- records -------------------------------------------------------------------------------

  /** The record a JSON text holds. */
  public static RunRecord readRecord(final String text) {
    final JsonNode node = tree(text);
    final JsonNode planning = node.get("planning");
    final JsonNode error = node.get("error");
    return new RunRecord(
        node.get("schema").asInt(),
        node.get("benchmark").asText(),
        node.get("run").asInt(),
        node.get("approach").asText(),
        node.get("status").asText(),
        text(node.get("reason")),
        new RunSeeds(node.at("/seeds/run").asLong(), node.at("/seeds/approach").asLong()),
        new Evaluations(node.at("/n_evals/requested").asInt(), node.at("/n_evals/done").asInt()),
        new Timing(number(node.at("/timing/optimisation_s")), number(node.at("/timing/total_s"))),
        text(node.get("code_version")),
        text(node.get("created_at")),
        readInstance(node.get("instance")),
        isNull(planning)
            ? null
            : new Planning(
                planning.get("promise").asText(),
                vector(planning.get("plan_efforts")),
                matrix(planning.get("scenario_efforts"))),
        strings(node.get("objectives")),
        readFront(node.get("front")),
        new Coverage(number(node.at("/coverage/cost")), number(node.at("/coverage/duration"))),
        isNull(error)
            ? null
            : new Failure(
                text(error.get("type")), text(error.get("message")), text(error.get("traceback"))));
  }

  /** The record as one line of JSON. */
  public static String write(final RunRecord record) {
    final ObjectNode node = NODES.objectNode();
    node.put("schema", record.schema());
    node.put("benchmark", record.benchmark());
    node.put("run", record.run());
    node.put("approach", record.approach());
    node.put("status", record.status());
    node.put("reason", record.reason());
    final ObjectNode seeds = node.putObject("seeds");
    seeds.put("run", record.seeds().run());
    seeds.put("approach", record.seeds().approach());
    final ObjectNode evaluations = node.putObject("n_evals");
    evaluations.put("requested", record.nEvals().requested());
    evaluations.put("done", record.nEvals().done());
    final ObjectNode timing = node.putObject("timing");
    timing.set("optimisation_s", number(record.timing().optimisationS()));
    timing.set("total_s", number(record.timing().totalS()));
    node.put("code_version", record.codeVersion());
    node.put("created_at", record.createdAt());
    node.set("instance", writeInstance(record.instance()));
    final Planning planning = record.planning();
    if (planning == null) {
      node.putNull("planning");
    } else {
      final ObjectNode planningNode = node.putObject("planning");
      planningNode.put("promise", planning.promise());
      planningNode.set("plan_efforts", vector(planning.planEfforts()));
      planningNode.set("scenario_efforts", matrix(planning.scenarioEfforts()));
    }
    node.set("objectives", strings(record.objectives()));
    node.set("front", writeFront(record.front()));
    final ObjectNode coverage = node.putObject("coverage");
    coverage.set("cost", number(record.coverage().cost()));
    coverage.set("duration", number(record.coverage().duration()));
    if (record.error() != null) {
      final ObjectNode error = node.putObject("error");
      error.put("type", record.error().type());
      error.put("message", record.error().message());
      error.put("traceback", record.error().traceback());
    }
    return serialise(node);
  }

  private static InstanceSummary readInstance(final JsonNode node) {
    final List<BoundIssue> issues = new ArrayList<>();
    for (final JsonNode issue : node.get("issues")) {
      issues.add(
          new BoundIssue(
              issue.get("task").asInt(),
              text(issue.get("id")),
              text(issue.get("key")),
              text(issue.get("project")),
              text(issue.get("issue_type")),
              number(issue.get("estimate")),
              number(issue.get("analogy")),
              number(issue.get("observed"))));
    }
    return new InstanceSummary(
        node.get("n_tasks").asInt(),
        node.get("n_employees").asInt(),
        text(node.get("source_project")),
        issues,
        // a record of schema 1 that failed before building its instance has no experience
        node.has("experience") ? vector(node.get("experience")) : new double[0],
        vector(node.get("salaries")));
  }

  private static ObjectNode writeInstance(final InstanceSummary instance) {
    final ObjectNode node = NODES.objectNode();
    node.put("n_tasks", instance.nTasks());
    node.put("n_employees", instance.nEmployees());
    node.put("source_project", instance.sourceProject());
    final ArrayNode issues = node.putArray("issues");
    for (final BoundIssue issue : instance.issues()) {
      final ObjectNode issueNode = issues.addObject();
      issueNode.put("task", issue.task());
      issueNode.put("id", issue.id());
      issueNode.put("key", issue.key());
      issueNode.put("project", issue.project());
      issueNode.put("issue_type", issue.issueType());
      issueNode.set("estimate", number(issue.estimate()));
      issueNode.set("analogy", number(issue.analogy()));
      issueNode.set("observed", number(issue.observed()));
    }
    node.set("experience", vector(instance.experience()));
    node.set("salaries", vector(instance.salaries()));
    return node;
  }

  private static Front readFront(final JsonNode node) {
    final JsonNode plans = node.get("plan_levels");
    final int[][][] levels = new int[plans.size()][][];
    for (int p = 0; p < levels.length; p++) {
      final JsonNode plan = plans.get(p);
      levels[p] = new int[plan.size()][];
      for (int e = 0; e < plan.size(); e++) {
        final JsonNode row = plan.get(e);
        levels[p][e] = new int[row.size()];
        for (int t = 0; t < row.size(); t++) {
          levels[p][e][t] = row.get(t).asInt();
        }
      }
    }
    return new Front(
        node.get("size").asInt(),
        levels,
        matrix(node.get("promises")),
        matrix(node.get("realised")),
        matrix(node.get("ratio")));
  }

  private static ObjectNode writeFront(final Front front) {
    final ObjectNode node = NODES.objectNode();
    node.put("size", front.size());
    final ArrayNode plans = node.putArray("plan_levels");
    for (final int[][] plan : front.planLevels()) {
      final ArrayNode planNode = plans.addArray();
      for (final int[] row : plan) {
        final ArrayNode rowNode = planNode.addArray();
        for (final int level : row) {
          rowNode.add(level);
        }
      }
    }
    node.set("promises", matrix(front.promises()));
    node.set("realised", matrix(front.realised()));
    node.set("ratio", matrix(front.ratio()));
    return node;
  }

  // --- study summaries -----------------------------------------------------------------------

  /** The study summary a JSON text holds. */
  public static StudySummary readStudySummary(final String text) {
    final JsonNode node = tree(text);
    final Map<String, Map<String, Double>> factors = new LinkedHashMap<>();
    node.get("factors")
        .properties()
        .forEach(base -> factors.put(base.getKey(), numbers(base.getValue())));
    final Map<String, BaseStatus> bases = new LinkedHashMap<>();
    node.get("bases")
        .properties()
        .forEach(
            base ->
                bases.put(
                    base.getKey(),
                    new BaseStatus(
                        text(base.getValue().get("approach")),
                        text(base.getValue().get("status")),
                        text(base.getValue().get("reason")),
                        base.getValue().get("front_size").asInt())));
    final Map<String, String> skipped = new LinkedHashMap<>();
    node.get("skipped")
        .properties()
        .forEach(base -> skipped.put(base.getKey(), text(base.getValue())));
    final Map<String, Competitor> competitors = new LinkedHashMap<>();
    node.get("competitors")
        .properties()
        .forEach(entry -> competitors.put(entry.getKey(), readCompetitor(entry.getValue())));
    return new StudySummary(
        node.get("schema").asInt(),
        text(node.get("benchmark")),
        node.get("run").asInt(),
        node.get("seed_run").asLong(),
        node.get("n_evals").asInt(),
        strings(node.get("objectives")),
        text(node.get("quantile_method")),
        factors,
        bases,
        skipped,
        readPair(node.get("shortest_realised")),
        competitors,
        strings(node.get("front")),
        readOracle(node.get("oracle")),
        text(node.get("created_at")));
  }

  /** The study summary as one line of JSON. */
  public static String write(final StudySummary summary) {
    final ObjectNode node = NODES.objectNode();
    node.put("schema", summary.schema());
    node.put("benchmark", summary.benchmark());
    node.put("run", summary.run());
    node.put("seed_run", summary.seedRun());
    node.put("n_evals", summary.nEvals());
    node.set("objectives", strings(summary.objectives()));
    node.put("quantile_method", summary.quantileMethod());
    final ObjectNode factors = node.putObject("factors");
    summary.factors().forEach((base, rungs) -> factors.set(base, numbers(rungs)));
    final ObjectNode bases = node.putObject("bases");
    summary
        .bases()
        .forEach(
            (base, status) -> {
              final ObjectNode baseNode = bases.putObject(base);
              baseNode.put("approach", status.approach());
              baseNode.put("status", status.status());
              baseNode.put("reason", status.reason());
              baseNode.put("front_size", status.frontSize());
            });
    final ObjectNode skipped = node.putObject("skipped");
    summary.skipped().forEach(skipped::put);
    node.set("shortest_realised", writePair(summary.shortestRealised()));
    final ObjectNode competitors = node.putObject("competitors");
    summary
        .competitors()
        .forEach((name, competitor) -> competitors.set(name, writeCompetitor(competitor)));
    node.set("front", strings(summary.front()));
    node.set("oracle", writeOracle(summary.oracle()));
    node.put("created_at", summary.createdAt());
    return serialise(node);
  }

  private static Competitor readCompetitor(final JsonNode node) {
    return new Competitor(
        text(node.get("base")),
        text(node.get("rung")),
        number(node.get("factor")),
        text(node.get("status")),
        text(node.get("reason")),
        number(node.get("met")),
        number(node.get("promised_cost")),
        number(node.get("promised_duration")),
        number(node.get("realised_over_promised_duration")),
        number(node.get("matched_factor")),
        number(node.get("gap")),
        number(node.get("cost_gap")),
        node.get("on_front").asBoolean());
  }

  private static ObjectNode writeCompetitor(final Competitor competitor) {
    final ObjectNode node = NODES.objectNode();
    node.put("base", competitor.base());
    node.put("rung", competitor.rung());
    node.set("factor", number(competitor.factor()));
    node.put("status", competitor.status());
    node.put("reason", competitor.reason());
    node.set("met", number(competitor.met()));
    node.set("promised_cost", number(competitor.promisedCost()));
    node.set("promised_duration", number(competitor.promisedDuration()));
    node.set("realised_over_promised_duration", number(competitor.realisedOverPromisedDuration()));
    node.set("matched_factor", number(competitor.matchedFactor()));
    node.set("gap", number(competitor.gap()));
    node.set("cost_gap", number(competitor.costGap()));
    node.put("on_front", competitor.onFront());
    return node;
  }

  private static Oracle readOracle(final JsonNode node) {
    final Map<String, Regret> regret = new LinkedHashMap<>();
    node.get("regret")
        .properties()
        .forEach(
            base ->
                regret.put(
                    base.getKey(),
                    new Regret(
                        number(base.getValue().get("cost")),
                        number(base.getValue().get("duration")),
                        number(base.getValue().get("hypervolume")))));
    final JsonNode shortest = node.get("shortest_realised");
    return new Oracle(
        text(node.get("approach")),
        text(node.get("status")),
        text(node.get("reason")),
        text(node.get("skipped")),
        isNull(shortest) ? null : readPair(shortest),
        regret,
        numbers(node.get("promise_against_ceiling")));
  }

  private static ObjectNode writeOracle(final Oracle oracle) {
    final ObjectNode node = NODES.objectNode();
    node.put("approach", oracle.approach());
    node.put("status", oracle.status());
    node.put("reason", oracle.reason());
    node.put("skipped", oracle.skipped());
    if (oracle.shortestRealised() == null) {
      node.putNull("shortest_realised");
    } else {
      node.set("shortest_realised", writePair(oracle.shortestRealised()));
    }
    final ObjectNode regret = node.putObject("regret");
    oracle
        .regret()
        .forEach(
            (base, values) -> {
              final ObjectNode baseNode = regret.putObject(base);
              baseNode.set("cost", number(values.cost()));
              baseNode.set("duration", number(values.duration()));
              baseNode.set("hypervolume", number(values.hypervolume()));
            });
    node.set("promise_against_ceiling", numbers(oracle.promiseAgainstCeiling()));
    return node;
  }

  private static Pair readPair(final JsonNode node) {
    return new Pair(number(node.get("cost")), number(node.get("duration")));
  }

  private static ObjectNode writePair(final Pair pair) {
    final ObjectNode node = NODES.objectNode();
    node.set("cost", number(pair.cost()));
    node.set("duration", number(pair.duration()));
    return node;
  }

  // --- shared --------------------------------------------------------------------------------

  static JsonNode tree(final String text) {
    try {
      return MAPPER.readTree(text);
    } catch (final JsonProcessingException e) {
      throw new IllegalArgumentException("not valid JSON: " + e.getOriginalMessage(), e);
    }
  }

  static String text(final JsonNode node) {
    if (node == null || node.isNull()) {
      return null;
    }
    return node.asText();
  }

  static String serialise(final JsonNode node) {
    try {
      return MAPPER.writeValueAsString(node);
    } catch (final JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }

  static boolean isNull(final JsonNode node) {
    return node == null || node.isNull() || node.isMissingNode();
  }

  /** A double; null (or absent) is NaN. */
  static double number(final JsonNode node) {
    return isNull(node) ? Double.NaN : node.asDouble();
  }

  /** A double; NaN and infinity are null. */
  static JsonNode number(final double value) {
    return Double.isFinite(value) ? NODES.numberNode(value) : NODES.nullNode();
  }

  static double[] vector(final JsonNode node) {
    final double[] values = new double[node.size()];
    for (int i = 0; i < values.length; i++) {
      values[i] = number(node.get(i));
    }
    return values;
  }

  static ArrayNode vector(final double[] values) {
    final ArrayNode node = NODES.arrayNode(values.length);
    for (final double value : values) {
      node.add(number(value));
    }
    return node;
  }

  static double[][] matrix(final JsonNode node) {
    final double[][] rows = new double[node.size()][];
    for (int i = 0; i < rows.length; i++) {
      rows[i] = vector(node.get(i));
    }
    return rows;
  }

  static ArrayNode matrix(final double[][] rows) {
    final ArrayNode node = NODES.arrayNode(rows.length);
    for (final double[] row : rows) {
      node.add(vector(row));
    }
    return node;
  }

  static List<String> strings(final JsonNode node) {
    final List<String> values = new ArrayList<>();
    node.forEach(value -> values.add(value.asText()));
    return values;
  }

  static ArrayNode strings(final List<String> values) {
    final ArrayNode node = NODES.arrayNode(values.size());
    values.forEach(node::add);
    return node;
  }

  /** A JSON object of numbers, in order; null is NaN. */
  static Map<String, Double> numbers(final JsonNode node) {
    final Map<String, Double> values = new LinkedHashMap<>();
    node.properties().forEach(entry -> values.put(entry.getKey(), number(entry.getValue())));
    return values;
  }

  static ObjectNode numbers(final Map<String, Double> values) {
    final ObjectNode node = NODES.objectNode();
    values.forEach((key, value) -> node.set(key, number(value)));
    return node;
  }

  private Json() {}
}
