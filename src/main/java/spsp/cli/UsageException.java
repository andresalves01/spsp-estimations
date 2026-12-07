package spsp.cli;

/**
 * A command line that does not fit the command: an unknown option, a missing value or one that does
 * not parse.
 */
public final class UsageException extends Exception {

  public UsageException(final String message) {
    super(message);
  }
}
