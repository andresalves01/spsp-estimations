package spsp.analysis;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * A {@link Table} as CSV: one header line, a missing value as an empty cell, booleans as {@code
 * True}/{@code False}, numbers as the shortest text that reads back the same double ({@code 1.0},
 * {@code 1e-05}), and a cell quoted only when it holds a comma, a quote or a line break.
 */
final class TableCsv {

  private TableCsv() {}

  static String write(final Table table) {
    final StringBuilder csv = new StringBuilder();
    csv.append(line(List.copyOf(table.columns()))).append('\n');
    for (final Table.Row row : table.rows()) {
      csv.append(line(table.columns().stream().map(row::get).toList())).append('\n');
    }
    return csv.toString();
  }

  private static String line(final List<Object> cells) {
    return cells.stream().map(TableCsv::cell).collect(Collectors.joining(","));
  }

  static String cell(final Object value) {
    if (value == null) {
      return "";
    }
    if (value instanceof Double number) {
      return number(number);
    }
    if (value instanceof Boolean flag) {
      return flag ? "True" : "False";
    }
    final String text = value.toString();
    if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
      return '"' + text.replace("\"", "\"\"") + '"';
    }
    return text;
  }

  /**
   * A double as text: empty for NaN, {@code inf}, the shortest round-trip digits,
   * positional between 1e-4 and 1e16 and scientific ({@code 1e-05}, {@code 1.5e+16}) outside.
   */
  static String number(final double value) {
    if (Double.isNaN(value)) {
      return "";
    }
    if (Double.isInfinite(value)) {
      return value > 0 ? "inf" : "-inf";
    }
    if (value == 0) {
      return Math.copySign(1, value) < 0 ? "-0.0" : "0.0";
    }
    final BigDecimal exact = new BigDecimal(Double.toString(value)).stripTrailingZeros();
    final String digits = exact.unscaledValue().abs().toString();
    final int exponent = digits.length() - 1 - exact.scale();
    final String sign = value < 0 ? "-" : "";
    if (exponent >= -4 && exponent < 16) {
      final String plain = exact.abs().toPlainString();
      return sign + (plain.contains(".") ? plain : plain + ".0");
    }
    final String mantissa =
        digits.length() == 1 ? digits : digits.charAt(0) + "." + digits.substring(1);
    final String power = String.format(Locale.ROOT, "%02d", Math.abs(exponent));
    return sign + mantissa + "e" + (exponent < 0 ? "-" : "+") + power;
  }
}
