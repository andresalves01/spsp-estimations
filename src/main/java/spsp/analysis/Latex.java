package spsp.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * LaTeX tables: {@code booktabs} tabulars inside a {@code table} float, or a {@code longtable}
 * for the long ones; decimal point; "--" for a missing value.
 */
final class Latex {

  private Latex() {}

  /** A column: its header (LaTeX), its alignment and how to write a row's cell (LaTeX). */
  record Column(String header, String align, Function<Table.Row, String> cell) {

    /** A text column, escaped. */
    static Column text(final String header, final String align, final String column) {
      return new Column(header, align, row -> escape(String.valueOf(row.get(column))));
    }
  }

  static String table(
      final Table table,
      final List<Column> columns,
      final String caption,
      final String label,
      final boolean isLong) {
    final String spec = columns.stream().map(Column::align).collect(Collectors.joining());
    final String header =
        columns.stream().map(Column::header).collect(Collectors.joining(" & ")) + " \\\\";
    final List<String> body = new ArrayList<>();
    for (final Table.Row row : table.rows()) {
      body.add(
          columns.stream().map(c -> c.cell().apply(row)).collect(Collectors.joining(" & "))
              + " \\\\");
    }
    final List<String> lines = new ArrayList<>();
    if (isLong) {
      lines.add("% " + label + ": needs \\usepackage{booktabs} and \\usepackage{longtable}");
      lines.add("\\begin{longtable}{" + spec + "}");
      lines.add("\\caption{" + caption + "}\\label{" + label + "} \\\\");
      lines.addAll(List.of("\\toprule", header, "\\midrule", "\\endfirsthead"));
      lines.addAll(List.of("\\toprule", header, "\\midrule", "\\endhead"));
      lines.addAll(List.of("\\bottomrule", "\\endlastfoot"));
      lines.addAll(body);
      lines.add("\\end{longtable}");
    } else {
      lines.add("% " + label + ": needs \\usepackage{booktabs}");
      lines.addAll(List.of("\\begin{table}[htbp]", "\\centering", "\\small"));
      lines.add("\\caption{" + caption + "}\\label{" + label + "}");
      lines.addAll(List.of("\\begin{tabular}{" + spec + "}", "\\toprule", header, "\\midrule"));
      lines.addAll(body);
      lines.addAll(List.of("\\bottomrule", "\\end{tabular}", "\\end{table}"));
    }
    lines.add("");
    return String.join("\n", lines);
  }

  /** LaTeX's special characters escaped with a backslash. */
  static String escape(final String text) {
    final StringBuilder escaped = new StringBuilder();
    for (final char c : text.toCharArray()) {
      if ("\\&%$#_{}".indexOf(c) >= 0) {
        escaped.append('\\');
      }
      escaped.append(c);
    }
    return escaped.toString();
  }

  /** A label escaped, with its "·" as {@code $\cdot$}. */
  static String label(final String label) {
    return escape(label).replace("·", "$\\cdot$");
  }

  /**
   * A number with {@code digits} decimals, the exact binary value rounded half to even; "--" when
   * missing.
   */
  static String number(final double value, final int digits) {
    if (Double.isNaN(value)) {
      return "--";
    }
    String text = new BigDecimal(value).setScale(digits, RoundingMode.HALF_EVEN).toPlainString();
    if (Math.copySign(1, value) < 0 && !text.startsWith("-")) {
      text = "-" + text;
    }
    return text;
  }

  static Function<Table.Row, String> number(final String column, final int digits) {
    return row -> number(row.number(column), digits);
  }

  /** An integer cell. */
  static Function<Table.Row, String> integer(final String column) {
    return row -> String.valueOf(row.integer(column));
  }

  /** "median [P25; P75]" of a column prefix, two decimals. */
  static Function<Table.Row, String> spread(final String prefix) {
    return row ->
        number(row.number(prefix + "_median"), 2)
            + " ["
            + number(row.number(prefix + "_p25"), 2)
            + "; "
            + number(row.number(prefix + "_p75"), 2)
            + "]";
  }
}
