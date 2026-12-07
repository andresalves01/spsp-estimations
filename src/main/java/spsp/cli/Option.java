package spsp.cli;

/**
 * One option a command accepts: {@code --name VALUE}. A value ending in {@code ...} takes several
 * values.
 */
public record Option(String name, String value, String help) {

  /** Whether the option takes several values after one {@code --name}. */
  public boolean takesSeveral() {
    return value.endsWith("...");
  }

  public String flag() {
    return "--" + name;
  }
}
