package spsp.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import org.junit.jupiter.api.Test;

/** Numbers as the Python tables printed them; expected values printed by Python 3. */
class NumberFormatTest {

  @Test
  void csvNumbersAreWrittenAsPythonsRepr() {
    assertEquals("1e-05", TableCsv.number(1e-05));
    assertEquals("0.0001", TableCsv.number(0.0001));
    assertEquals("1.5e+16", TableCsv.number(1.5e16));
    assertEquals("1e+16", TableCsv.number(1e16));
    assertEquals("123456789012345.6", TableCsv.number(123456789012345.6));
    assertEquals("0.30000000000000004", TableCsv.number(0.1 + 0.2));
    assertEquals("-2.5e-07", TableCsv.number(-2.5e-07));
    assertEquals("100.0", TableCsv.number(100.0));
    assertEquals("0.6666666666666666", TableCsv.number(2.0 / 3));
    assertEquals("0.0", TableCsv.number(0.0));
    assertEquals("", TableCsv.number(Double.NaN));
  }

  @Test
  void csvNumbersUseAsciiDigitsWhateverTheDefaultLocale() {
    final Locale before = Locale.getDefault(Locale.Category.FORMAT);
    Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("th-TH-u-nu-thai"));
    try {
      assertEquals("1.5e+16", TableCsv.number(1.5e16));
      assertEquals("-2.5e-07", TableCsv.number(-2.5e-07));
    } finally {
      Locale.setDefault(Locale.Category.FORMAT, before);
    }
  }

  @Test
  void csvCellsAreQuotedOnlyWhenNeeded() {
    assertEquals("Regression · P80", TableCsv.cell("Regression · P80"));
    assertEquals("\"a, b\"", TableCsv.cell("a, b"));
    assertEquals("False", TableCsv.cell(false));
    assertEquals("", TableCsv.cell(null));
    assertEquals("12", TableCsv.cell(12));
  }

  @Test
  void latexNumbersRoundTheExactValueHalfToEvenAsPythonsFormat() {
    assertEquals("0.12", Latex.number(0.125, 2));
    assertEquals("1.00", Latex.number(1.005, 2));
    assertEquals("-0.00", Latex.number(-0.001, 2));
    assertEquals("2.67", Latex.number(2.675, 2));
    assertEquals("0.50", Latex.number(0.5, 2));
    assertEquals("2.000", Latex.number(2.0, 3));
    assertEquals("--", Latex.number(Double.NaN, 2));
  }
}
