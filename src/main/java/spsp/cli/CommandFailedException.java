package spsp.cli;

import java.util.List;

/**
 * A command that stopped on a condition the user has to fix, carrying what to print.
 *
 * <p>The lines are pre-formatted, since a diagnostic may be one line or a paragraph. Printing and
 * the exit code stay in {@code spsp.App}.
 */
public final class CommandFailedException extends Exception {

  private final transient List<String> lines;

  public CommandFailedException(final String... lines) {
    this(List.of(lines));
  }

  public CommandFailedException(final List<String> lines) {
    super(String.join(System.lineSeparator(), lines));
    this.lines = List.copyOf(lines);
  }

  /** Exactly what to write to stderr. */
  public List<String> lines() {
    return lines;
  }
}
