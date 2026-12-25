import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Exposes TeaVM's initialization function as the WASI reactor initializer.
 *
 * <p>TeaVM's {@code _start} sets up the heap, but dprint loads WASI reactors and calls {@code
 * _initialize} instead. Usage: ChainStart input.wat output.wat.
 */
public final class ChainStart {
  private ChainStart() {}

  public static void main(String[] args) throws Exception {
    String wat = Files.readString(Path.of(args[0]));
    Matcher start = Pattern.compile("\\(export \"_start\" \\(func (\\S+)\\)\\)").matcher(wat);
    if (!start.find()) {
      throw new IllegalStateException("The module has no _start export");
    }
    Files.writeString(Path.of(args[1]), start.replaceFirst("(export \"_initialize\" (func $1))"));
  }
}
