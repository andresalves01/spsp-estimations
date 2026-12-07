package spsp.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * A study table: named columns and rows of cells, written as CSV by {@link Csv} and as LaTeX by
 * {@link Latex}. A cell is a {@link String}, an {@link Integer}, a {@link Double} or a {@link
 * Boolean}; a missing value is NaN for a number and null otherwise.
 */
public final class Table {

  private final List<String> columns;
  private final List<Row> rows = new ArrayList<>();

  public Table(final List<String> columns) {
    this.columns = List.copyOf(columns);
  }

  /** Adds a row; its cells are named by the columns, and a column it lacks is null. */
  Table add(final Map<String, Object> cells) {
    for (final String name : cells.keySet()) {
      if (!columns.contains(name)) {
        throw new IllegalArgumentException("no column " + name + " in " + columns);
      }
    }
    final Map<String, Object> row = new LinkedHashMap<>();
    for (final String column : columns) {
      row.put(column, cells.get(column));
    }
    rows.add(new Row(row));
    return this;
  }

  public List<String> columns() {
    return columns;
  }

  public List<Row> rows() {
    return Collections.unmodifiableList(rows);
  }

  public int size() {
    return rows.size();
  }

  /** The first row whose {@code column} equals {@code value}. */
  public Row row(final String column, final Object value) {
    return rows.stream()
        .filter(row -> Objects.equals(row.get(column), value))
        .findFirst()
        .orElseThrow(() -> new NoSuchElementException("no row with " + column + " = " + value));
  }

  /** The rows whose {@code column} equals {@code value}, in order. */
  public List<Row> rows(final String column, final Object value) {
    return rows.stream().filter(row -> Objects.equals(row.get(column), value)).toList();
  }

  /** The values of one column, in row order. */
  public List<Object> column(final String column) {
    return rows.stream().map(row -> row.get(column)).toList();
  }

  /** One row of a table, by column name. */
  public static final class Row {

    private final Map<String, Object> cells;

    private Row(final Map<String, Object> cells) {
      this.cells = cells;
    }

    public Object get(final String column) {
      if (!cells.containsKey(column)) {
        throw new NoSuchElementException("no column " + column + " in " + cells.keySet());
      }
      return cells.get(column);
    }

    /** A numeric cell as a double, NaN when missing. */
    public double number(final String column) {
      final Object value = get(column);
      return value == null ? Double.NaN : ((Number) value).doubleValue();
    }

    public int integer(final String column) {
      return ((Number) get(column)).intValue();
    }

    public String text(final String column) {
      return (String) get(column);
    }

    public boolean flag(final String column) {
      return (Boolean) get(column);
    }

    @Override
    public boolean equals(final Object other) {
      return other instanceof Row row && cells.equals(row.cells);
    }

    @Override
    public int hashCode() {
      return cells.hashCode();
    }

    @Override
    public String toString() {
      return cells.toString();
    }
  }

  @Override
  public boolean equals(final Object other) {
    return other instanceof Table table && columns.equals(table.columns) && rows.equals(table.rows);
  }

  @Override
  public int hashCode() {
    return Objects.hash(columns, rows);
  }

  @Override
  public String toString() {
    return columns + " " + rows;
  }
}
