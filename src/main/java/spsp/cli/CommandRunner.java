package spsp.cli;

/**
 * One command's work, given its parsed options.
 *
 * <p>A runner reads its options off {@link Arguments}, calls the module that does the work and
 * prints the result. It signals a condition the user has to fix with {@link
 * CommandFailedException} and a malformed option with {@link UsageException}, never with {@code
 * System.exit}: exit codes are decided in one place, {@code spsp.App}, so a runner stays testable
 * in the same JVM.
 */
@FunctionalInterface
public interface CommandRunner {

  void run(Arguments arguments) throws Exception;
}
