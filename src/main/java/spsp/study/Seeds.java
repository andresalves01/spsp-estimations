package spsp.study;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * The study's seeds: unsigned 32-bit values taken from the SHA-256 of their parts, so they are the
 * same on any machine. The run seed determines the instance; the approach seed gives each approach
 * of a run its own stream.
 */
public final class Seeds {

  private static final String SEPARATOR = "\u001f";

  /** The seed of any parts, each written with {@link String#valueOf(Object)}. */
  public static long derive(final Object... parts) {
    final String joined =
        Arrays.stream(parts).map(String::valueOf).collect(Collectors.joining(SEPARATOR));
    final byte[] digest = sha256(joined.getBytes(StandardCharsets.UTF_8));
    long seed = 0;
    for (int i = 3; i >= 0; i--) {
      seed = (seed << 8) | (digest[i] & 0xffL);
    }
    return seed;
  }

  /** The seed that alone determines the instance of a (benchmark instance, run). */
  public static long runSeed(final String benchmark, final int run) {
    return derive("run", benchmark, run);
  }

  /** The stream of one approach in one run, from the run seed and the approach's name. */
  public static long approachSeed(final long runSeed, final String approach) {
    return derive("approach", runSeed, approach);
  }

  private static byte[] sha256(final byte[] bytes) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(bytes);
    } catch (final NoSuchAlgorithmException e) {
      throw new IllegalStateException("every JVM provides SHA-256", e);
    }
  }

  private Seeds() {}
}
