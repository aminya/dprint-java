package dev.mridang.dprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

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
}
