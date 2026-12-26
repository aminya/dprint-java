import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chains TeaVM's exported start function into the start section of a module in text format.
 *
 * <p>TeaVM's {@code _start} export sets up the heap. dprint refuses a module with that export as a
 * WASI command, and not every dprint release calls a reactor's {@code _initialize}, so the module
 * runs the function on instantiation and no longer exports it. Usage: ChainStart input.wat
 * output.wat.
 */
public final class ChainStart {
  private ChainStart() {}

  public static void main(String[] args) throws Exception {
    String wat = Files.readString(Path.of(args[0]));
    Matcher start = Pattern.compile("\\(export \"_start\" \\(func (\\S+)\\)\\)").matcher(wat);
    Matcher existing = Pattern.compile("\\(start (\\S+)\\)").matcher(wat);
    if (!start.find() || !existing.find()) {
      throw new IllegalStateException("The module has no _start export or start section");
    }
    String init =
        "(func $init (call "
            + existing.group(1)
            + ") (call "
            + start.group(1)
            + "))\n (start $init)";
    Files.writeString(
        Path.of(args[1]), wat.replace(start.group(), "").replace(existing.group(), init));
  }
}
