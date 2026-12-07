package spsp.optimisation;

import java.util.function.Supplier;
import org.uma.jmetal.util.pseudorandom.JMetalRandom;
import org.uma.jmetal.util.pseudorandom.PseudoRandomGenerator;
import org.uma.jmetal.util.pseudorandom.impl.JavaRandomGenerator;

/**
 * jMetal's random singleton made per thread, so that optimisations running at the same time in
 * one process each draw from their own seeded stream.
 *
 * <p>jMetal 6 draws through the process-wide {@link JMetalRandom}: the initial population ({@code
 * DefaultDoubleSolution}), SBX and polynomial mutation by default, and the binary tournament
 * ({@code ListUtils.randomSelectionWithoutReplacement}), which takes no generator of its own. This
 * class installs, once, a generator behind the singleton that hands each call to the calling
 * thread's own {@link JavaRandomGenerator} ({@code java.util.Random}, jMetal's default). {@link
 * #seeded} gives the thread a generator seeded for one optimisation and takes it away after. A
 * thread with no seeded generator gets an unseeded one, as jMetal would give it.
 *
 * <p>This holds because jMetal's NSGA-II with a sequential evaluator draws only on the thread that
 * runs it.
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
