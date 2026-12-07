package spsp.cli;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The options given to one command, parsed against the options it declares. Each option is {@code
 * --name} followed by one value, or several up to the next {@code --}.
 */
public final class Arguments {

  private final Map<String, List<String>> values;

  private Arguments(final Map<String, List<String>> values) {
    this.values = values;
  }

  /** Parses {@code tokens} (the command line after the command's name) against {@code declared}. */
  public static Arguments parse(final List<Option> declared, final List<String> tokens)
      throws UsageException {
    final Map<String, Option> byFlag = new LinkedHashMap<>();
    declared.forEach(option -> byFlag.put(option.flag(), option));
    final Map<String, List<String>> values = new LinkedHashMap<>();
    int i = 0;
    while (i < tokens.size()) {
      final String token = tokens.get(i);
      final Option option = byFlag.get(token);
      if (option == null) {
        throw new UsageException(
            token.startsWith("--")
                ? "unknown option " + token + "; known: " + String.join(", ", byFlag.keySet())
                : "unexpected value " + token + " (values follow an option)");
      }
      i++;
      final List<String> given = new ArrayList<>();
      while (i < tokens.size() && !tokens.get(i).startsWith("--")) {
        given.add(tokens.get(i));
        i++;
      }
      if (given.isEmpty()) {
        throw new UsageException(token + " needs a value: " + option.value());
      }
      if (!option.takesSeveral() && given.size() > 1) {
        throw new UsageException(token + " takes one value, got " + String.join(" ", given));
      }
      values.computeIfAbsent(option.name(), name -> new ArrayList<>()).addAll(given);
    }
    return new Arguments(values);
  }

  public boolean has(final String name) {
    return values.containsKey(name);
  }

  /** Every value of the option, in order (empty when it was not given). */
  public List<String> strings(final String name) {
    return List.copyOf(values.getOrDefault(name, List.of()));
  }

  /** The option's value, when given; the last one when given more than once. */
  public Optional<String> string(final String name) {
    final List<String> given = values.get(name);
    return given == null ? Optional.empty() : Optional.of(given.get(given.size() - 1));
  }

  public Optional<Integer> integer(final String name) throws UsageException {
    final Optional<String> text = string(name);
    if (text.isEmpty()) {
      return Optional.empty();
    }
    try {
      return Optional.of(Integer.parseInt(text.get()));
    } catch (final NumberFormatException e) {
      throw new UsageException("--" + name + " needs an integer, got " + text.get());
    }
  }

  public Optional<Path> path(final String name) {
    return string(name).map(Path::of);
  }
}
