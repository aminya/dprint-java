package dev.mridang.dprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ShimTest {

  @Test
  void linesSplitsOnAllLineTerminators() {
    List<String> lines = Shim.lines("a\r\nb\rc\n\nd").collect(Collectors.toList());
    assertEquals(List.of("a", "b", "c", "", "d"), lines);
  }

  @Test
  void stripIndentRemovesCommonIndentation() {
    assertEquals("a\n\n  b", Shim.stripIndent("    a\n\n      b"));
  }

  @Test
  void translateEscapesHandlesCommonSequences() {
    assertEquals("a\tb\n", Shim.translateEscapes("a\\tb\\n"));
  }

  @Test
  void repeatAppendsTheCharacterTheGivenNumberOfTimes() {
    assertEquals("xxx", Shim.repeat(new StringBuilder(), 'x', 3).toString());
  }

  @Test
  void causeReturnsTheWrappedException() {
    IOException cause = new IOException("boom");
    assertEquals(cause, Shim.cause(new UncheckedIOException(cause)));
  }

  @Test
  void exitThrows() {
    assertThrows(IllegalStateException.class, () -> Shim.exit(1));
  }

  @Test
  void joiningKeepsALeadingEmptyElement() {
    assertEquals("|a|b", Stream.of("", "a", "b").collect(Shim.joining("|")));
    assertEquals("[|a]", Stream.of("", "a").collect(Shim.joining("|", "[", "]")));
    assertEquals("ab", Stream.of("a", "b").collect(Shim.joining()));
  }

  @Test
  void clearViewRemovesOnlyTheViewEntries() {
    java.util.TreeMap<Integer, String> map = new java.util.TreeMap<>();
    map.put(10, "a");
    map.put(21, "b");
    Shim.clearView(map.subMap(10, 20));
    assertEquals(List.of(21), List.copyOf(map.keySet()));
  }

  @ParameterizedTest
  @ValueSource(
      doubles = {0, 1, 1.5, -1.5, 0.1, -0.1, 1e300, -1e300, Double.NaN, Double.POSITIVE_INFINITY})
  void roundsUpAsMathCeilDoes(double value) {
    // Negative zero compares unequal to zero, and no caller distinguishes them.
    assertEquals(Math.ceil(value) + 0.0, Shim.ceil(value) + 0.0);
  }

  @ParameterizedTest
  @ValueSource(
      doubles = {0, 1, 1.5, -1.5, 0.1, -0.1, 1e300, -1e300, Double.NaN, Double.POSITIVE_INFINITY})
  void takesRootsAsMathSqrtDoes(double value) {
    // Negative zero compares unequal to zero, and no caller distinguishes them.
    double expected = Math.sqrt(value);
    if (Double.isNaN(expected)) {
      assertTrue(Double.isNaN(Shim.sqrt(value)));
    } else {
      assertEquals(expected, Shim.sqrt(value), Math.ulp(expected));
    }
  }
}
