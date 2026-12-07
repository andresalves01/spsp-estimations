package spsp.cli;

/**
 * One command's work, given its parsed options. Runners report problems with {@link
 * CommandFailedException} or {@link UsageException} instead of exiting, so they can be tested.
 */
@FunctionalInterface
public interface CommandRunner {

  void run(Arguments arguments) throws Exception;
}
