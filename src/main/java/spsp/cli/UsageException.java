package spsp.cli;

/**
 * A command line that does not fit the command: an unknown option, a missing value, a value that
 * does not parse. {@code spsp.App} prints the message and exits with the misuse code.
 */
public final class UsageException extends Exception {

  public UsageException(final String message) {
    super(message);
  }
}
