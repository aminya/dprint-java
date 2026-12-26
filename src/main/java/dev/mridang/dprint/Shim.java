package dev.mridang.dprint;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Spliterator;
import java.util.stream.Stream;

/** Stand-ins for JDK 11-21 methods that TeaVM's class library lacks. */
public final class Shim {
  private Shim() {}

  /**
   * Stand-in for {@code String.lines()}.
   *
   * @param s the s argument
   * @return the result
   */
  public static Stream<String> lines(String s) {
    List<String> out = new ArrayList<>();
    int start = 0;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\n' || c == '\r') {
        out.add(s.substring(start, i));
        if (c == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n') {
          i++;
        }
        start = i + 1;
      }
    }
    if (start < s.length()) {
      out.add(s.substring(start));
    }
    return out.stream();
  }

  /**
   * Stand-in for {@code String.stripIndent()}.
   *
   * @param s the s argument
   * @return the result
   */
  public static String stripIndent(String s) {
    List<String> ls = new ArrayList<>();
    lines(s).forEach(ls::add);
    if (s.endsWith("\n") || s.endsWith("\r")) {
      ls.add("");
    }
    int min = Integer.MAX_VALUE;
    for (int i = 0; i < ls.size(); i++) {
      String l = ls.get(i);
      boolean last = i == ls.size() - 1;
      if (l.trim().isEmpty() && !last) {
        continue;
      }
      int n = 0;
      while (n < l.length() && Character.isWhitespace(l.charAt(n))) {
        n++;
      }
      min = Math.min(min, n);
    }
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < ls.size(); i++) {
      String l = ls.get(i);
      l = l.trim().isEmpty() ? "" : l.substring(Math.min(min, l.length()));
      int e = l.length();
      while (e > 0 && Character.isWhitespace(l.charAt(e - 1))) {
        e--;
      }
      sb.append(l, 0, e);
      if (i < ls.size() - 1) {
        sb.append('\n');
      }
    }
    return sb.toString();
  }

  /**
   * Stand-in for {@code String.translateEscapes()}.
   *
   * @param s the s argument
   * @return the result
   */
  public static String translateEscapes(String s) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c != '\\' || i + 1 >= s.length()) {
        sb.append(c);
        continue;
      }
      c = s.charAt(++i);
      switch (c) {
        case 'n':
          sb.append('\n');
          break;
        case 't':
          sb.append('\t');
          break;
        case 'r':
          sb.append('\r');
          break;
        case 'b':
          sb.append('\b');
          break;
        case 'f':
          sb.append('\f');
          break;
        case 's':
          sb.append(' ');
          break;
        case '\n':
          break;
        default:
          if (c >= '0' && c <= '7') {
            int v = c - '0';
            int max = c <= '3' ? 2 : 1;
            while (max-- > 0
                && i + 1 < s.length()
                && s.charAt(i + 1) >= '0'
                && s.charAt(i + 1) <= '7') {
              v = v * 8 + (s.charAt(++i) - '0');
            }
            sb.append((char) v);
          } else {
            sb.append(c);
          }
      }
    }
    return sb.toString();
  }

  /**
   * Stand-in for {@code StringBuilder.repeat(int, int)}.
   *
   * @param sb the sb argument
   * @param codePoint the codePoint argument
   * @param count the count argument
   * @return the result
   */
  public static StringBuilder repeat(StringBuilder sb, int codePoint, int count) {
    for (int i = 0; i < count; i++) {
      sb.appendCodePoint(codePoint);
    }
    return sb;
  }

  /**
   * Stand-in for {@code UncheckedIOException.getCause()}.
   *
   * @param e the e argument
   * @return the result
   */
  public static IOException cause(UncheckedIOException e) {
    Throwable t = e;
    return Objects.requireNonNull((IOException) t.getCause());
  }

  /**
   * Stand-in for {@code System.exit}, which cannot end a Wasm module.
   *
   * @param status the status argument
   */
  @SuppressWarnings("DoNotCallSuggester")
  public static void exit(int status) {
    throw new IllegalStateException("exit " + status);
  }

  /**
   * Stand-in for {@code Integer.min}.
   *
   * @param a the a argument
   * @param b the b argument
   * @return the result
   */
  public static int min(int a, int b) {
    return a < b ? a : b;
  }

  /**
   * Stand-in for {@code Spliterators.iterator}.
   *
   * @param <T> the element type
   * @param sp the sp argument
   * @return the result
   */
  public static <T> Iterator<T> iterator(Spliterator<? extends T> sp) {
    List<T> buf = new ArrayList<>();
    sp.forEachRemaining(buf::add);
    return buf.iterator();
  }

  /**
   * Clears a map view entry by entry, because TeaVM clears the whole backing map.
   *
   * @param m the m argument
   */
  public static void clearView(java.util.Map<?, ?> m) {
    for (Object k : new ArrayList<Object>(m.keySet())) {
      m.remove(k);
    }
  }

  /**
   * Collector that keeps a leading empty element, which TeaVM drops.
   *
   * @return the result
   */
  public static java.util.stream.Collector<CharSequence, ?, String> joining() {
    return joining("", "", "");
  }

  /**
   * Collector that keeps a leading empty element, which TeaVM drops.
   *
   * @param d the d argument
   * @return the result
   */
  public static java.util.stream.Collector<CharSequence, ?, String> joining(CharSequence d) {
    return joining(d, "", "");
  }

  /**
   * Collector that keeps a leading empty element, which TeaVM drops.
   *
   * @param d the d argument
   * @param prefix the prefix argument
   * @param suffix the suffix argument
   * @return the result
   */
  public static java.util.stream.Collector<CharSequence, ?, String> joining(
      CharSequence d, CharSequence prefix, CharSequence suffix) {
    return java.util.stream.Collector.of(
        () -> new ArrayList<CharSequence>(),
        (l, x) -> l.add(x),
        (a, b) -> {
          a.addAll(b);
          return a;
        },
        l -> prefix + String.join(d, l) + suffix);
  }

  /**
   * Stand-in for {@code Math.ceil}.
   *
   * @param value the value
   * @return the smallest integer that is not less than the value
   */
  public static double ceil(double value) {
    if (Double.isNaN(value) || value >= 4503599627370496.0 || value <= -4503599627370496.0) {
      return value;
    }
    double truncated = (long) value;
    return truncated < value ? truncated + 1 : truncated;
  }

  /**
   * Stand-in for {@code Math.sqrt}.
   *
   * @param value the value
   * @return the square root
   */
  public static double sqrt(double value) {
    if (value < 0) {
      return Double.NaN;
    }
    if (value == 0 || Double.isNaN(value) || Double.isInfinite(value)) {
      return value;
    }
    double root = Double.longBitsToDouble((Double.doubleToLongBits(value) >> 1) + (1023L << 51));
    for (int i = 0; i < 6; i++) {
      root = (root + value / root) / 2;
    }
    return root;
  }
}
