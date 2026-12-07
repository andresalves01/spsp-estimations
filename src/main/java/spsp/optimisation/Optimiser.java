package spsp.optimisation;

import java.util.List;
import org.uma.jmetal.algorithm.multiobjective.nsgaii.NSGAII;
import org.uma.jmetal.operator.crossover.impl.SBXCrossover;
import org.uma.jmetal.operator.mutation.impl.PolynomialMutation;
import org.uma.jmetal.operator.selection.impl.BinaryTournamentSelection;
import org.uma.jmetal.solution.doublesolution.DoubleSolution;
import org.uma.jmetal.util.comparator.RankingAndCrowdingDistanceComparator;
import org.uma.jmetal.util.comparator.dominanceComparator.impl.DominanceWithConstraintsComparator;
import org.uma.jmetal.util.evaluator.impl.SequentialSolutionListEvaluator;
import spsp.instance.Instance;
import spsp.planning.PlanningInputs;

/**
 * NSGA-II as Chicano et al. (2011) ran it in jMetal: population 100, SBX with probability 0.9 and
 * distribution index 20, polynomial mutation with probability 1/n and distribution index 20, binary
 * tournament on rank and crowding distance, and a given number of evaluations (100,000 in the
 * study, as in Chicano et al. 2011).
 *
 * <p>Constraints are handled by Deb et al.'s (2002) constraint domination on the overall
 * constraint violation, the sum of the violations. jMetal 6's NSGA-II ranks without
 * constraints unless given a comparator that has them, so {@link
 * DominanceWithConstraintsComparator} is passed explicitly.
 *
 * <p>One optimisation is reproducible from its seed, also with other optimisations running at the
 * same time in other threads ({@link PerThreadRandom}); it runs entirely on the calling thread.
 */
public final class Optimiser {

  public static final int POPULATION = 100;
  public static final double CROSSOVER_PROBABILITY = 0.9;
  public static final double CROSSOVER_DISTRIBUTION_INDEX = 20;
  public static final double MUTATION_DISTRIBUTION_INDEX = 20;
  public static final int DEFAULT_EVALUATIONS = 100_000;

  private Optimiser() {}

  /**
   * Runs NSGA-II on the instance with the planning inputs and returns the final front of the last
   * population (empty when it holds no feasible plan).
   *
   * @param evaluations the budget; jMetal stops at the first whole generation that reaches it
   * @param seed the approach seed (spsp.study.Seeds)
   */
  public static FinalFront optimise(
      final Instance instance,
      final PlanningInputs planning,
      final int evaluations,
      final long seed) {
    final SpspProblem problem = new SpspProblem(instance, planning);
    final List<DoubleSolution> population =
        PerThreadRandom.seeded(seed, () -> run(problem, evaluations));
    final double[][] genes = new double[population.size()][];
    final double[][] objectives = new double[population.size()][];
    final int[] violations = new int[population.size()];
    for (int p = 0; p < population.size(); p++) {
      final DoubleSolution solution = population.get(p);
      genes[p] = solution.variables().stream().mapToDouble(Double::doubleValue).toArray();
      objectives[p] = solution.objectives().clone();
      violations[p] = (int) -solution.constraints()[0];
    }
    return FinalFront.of(
        instance.nEmployees(),
        instance.nTasks(),
        genes,
        objectives,
        violations,
        problem.evaluations());
  }

  private static List<DoubleSolution> run(final SpspProblem problem, final int evaluations) {
    final NSGAII<DoubleSolution> nsga2 =
        new NSGAII<>(
            problem,
            evaluations,
            POPULATION,
            POPULATION,
            POPULATION,
            new SBXCrossover(CROSSOVER_PROBABILITY, CROSSOVER_DISTRIBUTION_INDEX),
            new PolynomialMutation(
                1.0 / problem.numberOfVariables(), MUTATION_DISTRIBUTION_INDEX),
            new BinaryTournamentSelection<>(new RankingAndCrowdingDistanceComparator<>()),
            new DominanceWithConstraintsComparator<>(),
            new SequentialSolutionListEvaluator<>());
    nsga2.run();
    return nsga2.getPopulation();
  }
}
