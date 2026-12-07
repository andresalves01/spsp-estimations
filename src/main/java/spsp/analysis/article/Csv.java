package spsp.analysis.article;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * One of the study's CSVs as written by {@code analyse}: a header, then one row per line, fields
 * separated by commas and quoted with {@code "} when they hold a comma, a quote or a line break.
 *
 * <p>An empty cell (or {@code nan}) is read as NaN.
 */
final class Csv {

  private final Path file;
  private final Map<String, Integer> columns;
  private final List<Row> rows;

  private Csv(final Path file, final List<String> header, final List<List<String>> cells) {
    this.file = file;
    this.columns =
        IntStream.range(0, header.size())
            .boxed()
            .collect(Collectors.toUnmodifiableMap(header::get, Function.identity(), (a, b) -> a));
    this.rows = cells.stream().map(Row::new).toList();
  }

  static Csv read(final Path file) throws IOException {
    final List<List<String>> records = parse(Files.readString(file, StandardCharsets.UTF_8));
    if (records.isEmpty()) {
      throw new IOException(file + " is empty");
    }
    return new Csv(file, records.get(0), records.subList(1, records.size()));
  }

  List<Row> rows() {
    return rows;
  }

  /** The file it was read from. */
  Path file() {
    return file;
  }

  /** One data row, read by column name. */
  final class Row {
    private final List<String> cells;

    private Row(final List<String> cells) {
      this.cells = cells;
    }

    /** The cell as written (empty when the row is shorter than the header). */
    String text(final String column) {
      final Integer index = columns.get(column);
      if (index == null) {
        throw new IllegalArgumentException(file + " has no column " + column);
      }
      return index < cells.size() ? cells.get(index) : "";
    }

    /** The cell as a number; NaN when it is empty. */
    double number(final String column) {
      final String text = text(column).strip();
      return switch (text.toLowerCase(Locale.ROOT)) {
        case "", "nan" -> Double.NaN;
        case "inf" -> Double.POSITIVE_INFINITY;
        case "-inf" -> Double.NEGATIVE_INFINITY;
        default -> {
          try {
            yield Double.parseDouble(text);
          } catch (final NumberFormatException e) {
            throw new IllegalArgumentException(
                file + ": column " + column + " holds " + text + ", not a number", e);
          }
        }
      };
    }
  }

  private static List<List<String>> parse(final String text) {
    final List<List<String>> records = new ArrayList<>();
    List<String> record = new ArrayList<>();
    final StringBuilder field = new StringBuilder();
    boolean quoted = false;
    boolean pending = false; // a record has started on this line
    for (int i = 0; i < text.length(); i++) {
      final char c = text.charAt(i);
      if (quoted) {
        if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
          field.append('"');
          i++;
        } else if (c == '"') {
          quoted = false;
        } else {
          field.append(c);
        }
      } else if (c == '"') {
        quoted = true;
        pending = true;
      } else if (c == ',') {
        record.add(field.toString());
        field.setLength(0);
        pending = true;
      } else if (c == '\n' || c == '\r') {
        if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
          i++;
        }
        if (pending || field.length() > 0) {
          record.add(field.toString());
          records.add(record);
        }
        record = new ArrayList<>();
        field.setLength(0);
        pending = false;
      } else {
        field.append(c);
        pending = true;
      }
    }
    if (pending || field.length() > 0) {
      record.add(field.toString());
      records.add(record);
    }
    return records;
  }
}
