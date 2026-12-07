package spsp;

import java.io.PrintStream;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import spsp.cli.Command;
import spsp.cli.CommandFailedException;
import spsp.cli.Help;
import spsp.cli.UsageException;

/**
 * The {@code spsp} launcher: selects a command, hands it the rest of the command line and turns
 * the way it ended into an exit code. Nothing else lives here.
 *
 * <p>The packages below it:
 *
 * <pre>
 *   spsp.cli           the command runner, the help, one runner per command
 *   spsp.data          data/: the Malaga instances and the TCC tables
 *   spsp.instance      an instance from a benchmark instance, a run seed and the data
 *   spsp.planning      the planning approaches, by name
 *   spsp.evaluation    cost, duration and violations of plans over scenarios
 *   spsp.optimisation  the jMetal problem, NSGA-II, the final front
 *   spsp.study         seeds, records and their store, judging, study summaries
 *   spsp.analysis      tables, statistics, figures, the article's assets
 *   spsp.sanity        the sanity check against Chicano et al. (2011)
 * </pre>
 */
public final class App {

  /** A command that stopped on a condition the user has to fix, or that threw. */
  public static final int EXIT_FAILED = 1;

  /** A command line that does not fit: unknown command or option, malformed value. */
  public static final int EXIT_MISUSE = 2;

  public static void main(final String[] args) {
    final int code = run(args, System.out, System.err);
    if (code != 0) {
      System.exit(code);
    }
  }

  /** Runs the command line and returns its exit code, printing to {@code out} and {@code err}. */
  public static int run(final String[] args, final PrintStream out, final PrintStream err) {
    final String token = args.length == 0 ? "help" : args[0];
    if (Help.requestedBy(token)) {
      Help.print(out);
      return 0;
    }
    final Optional<Command> selected = Command.parse(token);
    if (selected.isEmpty()) {
      err.println("unknown command: " + token + " (spsp help lists them)");
      return EXIT_MISUSE;
    }
    final List<String> rest = Arrays.asList(args).subList(1, args.length);
    try {
      selected.get().run(rest);
      return 0;
    } catch (final UsageException e) {
      err.println(token + ": " + e.getMessage());
      return EXIT_MISUSE;
    } catch (final CommandFailedException e) {
      e.lines().forEach(err::println);
      return EXIT_FAILED;
    } catch (final Exception e) {
      err.println(token + " failed:");
      e.printStackTrace(err);
      return EXIT_FAILED;
    }
  }

  private App() {}
}
