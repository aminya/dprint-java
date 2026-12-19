import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chains TeaVM's exported start function into the start section of a module in text format.
 *
 * <p>dprint never calls the {@code _start} export, which sets up TeaVM's heap, so the module must
 * run it on instantiation. Usage: ChainStart input.wat output.wat.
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
    Files.writeString(Path.of(args[1]), wat.replace(existing.group(), init));
  }
}
