package dev.mridang.dprint;

import com.google.googlejavaformat.java.Formatter;
import com.google.googlejavaformat.java.JavaFormatterOptions;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.teavm.interop.Address;
import org.teavm.interop.Export;

/** dprint Wasm plugin, schema version 4. Wasm is single threaded, so the state is static. */
public final class Plugin {
  private static byte[] shared = new byte[0];
  private static final Map<Integer, String> STYLES = new HashMap<>();
  private static final Pattern STYLE =
      Pattern.compile("\\\"style\\\"\\s*:\\s*\\\"([^\\\"\\\\]*)\\\"");
  private static byte[] formatted = new byte[0];
  private static byte[] errorText = new byte[0];

  private Plugin() {}

  /**
   * Entry point required by TeaVM; dprint calls the exported functions instead.
   *
   * @param args unused
   */
  public static void main(String[] args) {}

  private static int put(byte[] bytes) {
    shared = bytes;
    return bytes.length;
  }

  private static int put(String text) {
    return put(text.getBytes(StandardCharsets.UTF_8));
  }

  private static String style(int id) {
    String style = STYLES.get(id);
    return style == null ? "google" : style;
  }

  /**
   * Exported to dprint as {@code dprint_plugin_version_4}.
   *
   * @return the result
   */
  @Export(name = "dprint_plugin_version_4")
  public static int dprintPluginVersion4() {
    return 4;
  }

  /**
   * Exported to dprint as {@code get_shared_bytes_ptr}.
   *
   * @return the result
   */
  @Export(name = "get_shared_bytes_ptr")
  public static int getSharedBytesPtr() {
    return Address.ofData(shared).toInt();
  }

  /**
   * Exported to dprint as {@code clear_shared_bytes}.
   *
   * @param size the size argument
   * @return the result
   */
  @Export(name = "clear_shared_bytes")
  public static int clearSharedBytes(int size) {
    shared = new byte[size];
    return getSharedBytesPtr();
  }

  /**
   * Exported to dprint as {@code get_plugin_info}.
   *
   * @return the result
   */
  @Export(name = "get_plugin_info")
  public static int getPluginInfo() {
    return put(
        "{\"name\":\"dprint-plugin-java\",\"version\":\""
            + PluginVersion.VERSION
            + "\",\"configKey\":\"java\","
            + "\"helpUrl\":\"https://github.com/mridang/dprint-java\","
            + "\"configSchemaUrl\":\"\",\"supportsRangeFormatting\":false}");
  }

  /**
   * Exported to dprint as {@code get_license_text}.
   *
   * @return the result
   */
  @Export(name = "get_license_text")
  public static int getLicenseText() {
    return put("Apache License 2.0. Includes google-java-format.");
  }

  /**
   * Exported to dprint as {@code register_config}.
   *
   * @param id the id argument
   */
  @Export(name = "register_config")
  public static void registerConfig(int id) {
    Matcher style = STYLE.matcher(new String(shared, StandardCharsets.UTF_8));
    STYLES.put(id, style.find() ? style.group(1) : "google");
  }

  /**
   * Exported to dprint as {@code release_config}.
   *
   * @param id the id argument
   */
  @Export(name = "release_config")
  public static void releaseConfig(int id) {
    STYLES.remove(id);
  }

  /**
   * Exported to dprint as {@code get_config_diagnostics}.
   *
   * @param id the id argument
   * @return the result
   */
  @Export(name = "get_config_diagnostics")
  public static int getConfigDiagnostics(int id) {
    String style = style(id);
    if (style.equals("google") || style.equals("aosp")) {
      return put("[]");
    }
    return put("[{\"propertyName\":\"style\",\"message\":" + "\"Expected google or aosp.\"}]");
  }

  /**
   * Exported to dprint as {@code get_resolved_config}.
   *
   * @param id the id argument
   * @return the result
   */
  @Export(name = "get_resolved_config")
  public static int getResolvedConfig(int id) {
    return put("{\"style\":\"" + style(id) + "\"}");
  }

  /**
   * Exported to dprint as {@code get_config_file_matching}.
   *
   * @param id the id argument
   * @return the result
   */
  @Export(name = "get_config_file_matching")
  public static int getConfigFileMatching(int id) {
    return put("{\"fileExtensions\":[\"java\"],\"fileNames\":[]}");
  }

  /** Exported to dprint as {@code set_override_config}. */
  @Export(name = "set_override_config")
  public static void setOverrideConfig() {}

  /** Exported to dprint as {@code set_file_path}. */
  @Export(name = "set_file_path")
  public static void setFilePath() {}

  /**
   * Exported to dprint as {@code format}.
   *
   * @param id the id argument
   * @return the result
   */
  @Export(name = "format")
  public static int format(int id) {
    String source = new String(shared, StandardCharsets.UTF_8);
    try {
      JavaFormatterOptions options =
          JavaFormatterOptions.builder()
              .style(
                  style(id).equals("aosp")
                      ? JavaFormatterOptions.Style.AOSP
                      : JavaFormatterOptions.Style.GOOGLE)
              .build();
      String result = new Formatter(options).formatSourceAndFixImports(source);
      if (result.equals(source)) {
        return 0;
      }
      formatted = result.getBytes(StandardCharsets.UTF_8);
      return 1;
    } catch (Throwable e) {
      String msg = e.getMessage() != null ? e.getMessage() : String.valueOf(e);
      errorText = msg.getBytes(StandardCharsets.UTF_8);
      return 2;
    }
  }

  /**
   * Exported to dprint as {@code get_formatted_text}.
   *
   * @return the result
   */
  @Export(name = "get_formatted_text")
  public static int getFormattedText() {
    return put(formatted);
  }

  /**
   * Exported to dprint as {@code get_error_text}.
   *
   * @return the result
   */
  @Export(name = "get_error_text")
  public static int getErrorText() {
    return put(errorText);
  }
}
