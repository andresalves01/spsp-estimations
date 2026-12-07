package spsp.cli;

import java.util.List;

/** A command that stopped on a condition the user has to fix, with the lines to print. */
public final class CommandFailedException extends Exception {

  private final transient List<String> lines;

  public CommandFailedException(final String... lines) {
    this(List.of(lines));
  }

  public CommandFailedException(final List<String> lines) {
    super(String.join(System.lineSeparator(), lines));
    this.lines = List.copyOf(lines);
  }

  public List<String> lines() {
    return lines;
  }
}
