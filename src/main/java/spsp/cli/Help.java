package spsp.cli;

import java.io.PrintStream;
import java.util.Set;

/**
 * The {@code help} text: what the launcher is for, then every command in the order a study takes
 * them, each with its description and options, as written in {@link Command}.
 */
public final class Help {

  private static final Set<String> ALIASES = Set.of("help", "--help", "-h");
  private static final int INDENT = 2;
  private static final int DESCRIPTION_INDENT = 6;
  private static final int OPTION_COLUMN = 28;

  /** Whether {@code token} asks for the help. */
  public static boolean requestedBy(final String token) {
    return ALIASES.contains(token);
  }

  public static void print(final PrintStream out) {
    out.println(
        """
        Robust multi-objective software project scheduling with NSGA-II, planned with the TCC's
        estimation errors.

        Usage: spsp <command> [--option value...]

        Run from the repo root (or set SPSP_ROOT): data/ is read from there and results/ is the
        default results folder. The study runs run-grid, then summarise-study, then analyse,
        then article-assets.

        Commands:
        """);
    for (final Command command : Command.values()) {
      out.println(" ".repeat(INDENT) + command.token());
      out.print(command.help().stripTrailing().indent(DESCRIPTION_INDENT));
      for (final Option option : command.options()) {
        final String usage = option.flag() + " " + option.value();
        final String padded =
            usage.length() + 2 <= OPTION_COLUMN
                ? String.format("%-" + OPTION_COLUMN + "s", usage)
                : usage + System.lineSeparator() + " ".repeat(DESCRIPTION_INDENT + OPTION_COLUMN);
        out.println(" ".repeat(DESCRIPTION_INDENT) + padded + option.help());
      }
      out.println();
    }
  }

  private Help() {}
}
