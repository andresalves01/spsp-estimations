package spsp.optimisation;

import java.util.function.Supplier;
import org.uma.jmetal.util.pseudorandom.JMetalRandom;
import org.uma.jmetal.util.pseudorandom.PseudoRandomGenerator;
import org.uma.jmetal.util.pseudorandom.impl.JavaRandomGenerator;

/**
 * Makes jMetal's global random generator per thread, so that optimisations running in parallel each
 * use their own seeded stream.
 *
 * <p>jMetal draws the initial population, SBX, the mutation and the tournament from the process-
 * wide {@link JMetalRandom}. This class puts behind it a generator that forwards each call to the
 * calling thread's own {@link JavaRandomGenerator}. That works because NSGA-II with a sequential
 * evaluator only draws on the thread that runs it.
 */
final class PerThreadRandom implements PseudoRandomGenerator {

  private static final long serialVersionUID = 1L;

  private static final ThreadLocal<PseudoRandomGenerator> CURRENT =
      ThreadLocal.withInitial(JavaRandomGenerator::new);

  static {
    JMetalRandom.getInstance().setRandomGenerator(new PerThreadRandom());
  }

  private PerThreadRandom() {}

  /** Runs {@code body} with the calling thread drawing jMetal's numbers from {@code seed}. */
  static <T> T seeded(final long seed, final Supplier<T> body) {
    CURRENT.set(new JavaRandomGenerator(seed));
    try {
      return body.get();
    } finally {
      CURRENT.remove();
    }
  }

  @Override
  public int nextInt(final int lowerBound, final int upperBound) {
    return CURRENT.get().nextInt(lowerBound, upperBound);
  }

  @Override
  public double nextDouble(final double lowerBound, final double upperBound) {
    return CURRENT.get().nextDouble(lowerBound, upperBound);
  }

  @Override
  public double nextDouble() {
    return CURRENT.get().nextDouble();
  }

  @Override
  public void setSeed(final long seed) {
    CURRENT.get().setSeed(seed);
  }

  @Override
  public long getSeed() {
    return CURRENT.get().getSeed();
  }

  @Override
  public String getName() {
    return "PerThreadRandom";
  }
}
