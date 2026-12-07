package spsp.cli;

/**
 * One option a command accepts: {@code --name VALUE}.
 *
 * <p>Every option takes at least one value; {@code value} is the placeholder shown in the help, and
 * one ending in {@code ...} takes several ({@code --runs 0-3 7}). Giving an option twice appends
 * its values, which is how {@code sanity-check}'s repeatable {@code --benchmark} works.
 *
 * @param name the option without its dashes, for example {@code results}
 * @param value the placeholder of its value in the help, for example {@code DIR} or {@code N...}
 * @param help what it does and its default, one line
 */
public record Option(String name, String value, String help) {

  /** Whether the option takes several values after one {@code --name}. */
  public boolean takesSeveral() {
    return value.endsWith("...");
  }

  /** {@code --name}, as typed. */
  public String flag() {
    return "--" + name;
  }
}
