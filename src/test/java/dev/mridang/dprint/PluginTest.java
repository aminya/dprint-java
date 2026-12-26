package dev.mridang.dprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dylibso.chicory.compiler.MachineFactoryCompiler;
import com.dylibso.chicory.runtime.ExportFunction;
import com.dylibso.chicory.runtime.Instance;
import com.dylibso.chicory.runtime.Memory;
import com.dylibso.chicory.wasm.Parser;
import com.dylibso.chicory.wasm.WasmModule;
import com.dylibso.chicory.wasm.types.ExportSection;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PluginTest {

  private static Instance instance;

  @BeforeAll
  static void load() {
    WasmModule module = Parser.parse(new File(System.getProperty("plugin.wasm")));
    instance = Instance.builder(module).withMachineFactory(MachineFactoryCompiler::compile).build();
    instance.export("register_config").apply(1);
  }

  private static String read(long length) {
    int pointer = (int) instance.export("get_shared_bytes_ptr").apply()[0];
    Memory memory = instance.memory();
    return new String(memory.readBytes(pointer, (int) length), StandardCharsets.UTF_8);
  }

  private static long format(String source) {
    byte[] bytes = source.getBytes(StandardCharsets.UTF_8);
    int pointer = (int) instance.export("clear_shared_bytes").apply(bytes.length)[0];
    instance.memory().write(pointer, bytes);
    return instance.export("format").apply(1)[0];
  }

  private static String formatted() {
    ExportFunction text = instance.export("get_formatted_text");
    return read(text.apply()[0]);
  }

  @Test
  void isNotAWasiCommand() {
    ExportSection exports =
        Parser.parse(new File(System.getProperty("plugin.wasm"))).exportSection();
    assertTrue(
        IntStream.range(0, exports.exportCount())
            .noneMatch(i -> "_start".equals(exports.getExport(i).name())));
  }

  @Test
  void speaksTheDprintSchemaVersionFour() {
    assertEquals(4, instance.export("dprint_plugin_version_4").apply()[0]);
  }

  @Test
  void reportsThePluginInformation() {
    long length = instance.export("get_plugin_info").apply()[0];
    assertTrue(read(length).contains("\"configKey\":\"java\""));
  }

  @Test
  void formatsJavaSourceAndRemovesUnusedImports() {
    String source = "import java.io.File;\nclass A{int f( int a){return a;}}\n";
    assertEquals(1, format(source));
    assertEquals("class A {\n  int f(int a) {\n    return a;\n  }\n}\n", formatted());
  }

  @Test
  void keepsEnumConstantSemicolons() {
    assertEquals(1, format("enum E { X; int y; }\n"));
    assertEquals("enum E {\n  X;\n  int y;\n}\n", formatted());
  }

  @Test
  void keepsBlankLinesInTextBlocks() {
    String source = "class A {\n  String s = \"\"\"\n\n    a\n    \"\"\";\n}\n";
    assertEquals(1, format(source));
    assertTrue(formatted().contains("\"\"\"\n\n"));
  }

  @Test
  void reportsSyntaxErrors() {
    assertEquals(2, format("class Broken {\n  void f( {\n}\n"));
    long length = instance.export("get_error_text").apply()[0];
    assertTrue(read(length).contains("1:"));
  }

  private static void configure(int id, String style) {
    byte[] bytes =
        ("{\"plugin\":{\"style\":\"" + style + "\"},\"global\":{}}")
            .getBytes(StandardCharsets.UTF_8);
    int pointer = (int) instance.export("clear_shared_bytes").apply(bytes.length)[0];
    instance.memory().write(pointer, bytes);
    instance.export("register_config").apply(id);
  }

  @Test
  void keepsWorkingAfterManyFilesInOneInstance() {
    // TeaVM's weak references made the collector read invalid memory within a thousand files.
    for (int i = 0; i < 20_000; i++) {
      assertEquals(1, format("class A{int f( int a){return a;}}\n"), "file " + i);
    }
  }

  @Test
  void keepsTheStyleOfEachConfiguration() {
    configure(7, "aosp");
    configure(8, "google");
    long length = instance.export("get_resolved_config").apply(7)[0];
    assertEquals("{\"style\":\"aosp\"}", read(length));
  }

  @Test
  void diagnosesAnUnknownStyle() {
    configure(9, "android");
    long length = instance.export("get_config_diagnostics").apply(9)[0];
    assertTrue(read(length).contains("\"propertyName\":\"style\""));
  }

  @Test
  void leavesFormattedSourceUnchanged() {
    assertEquals(0, format("interface I {\n  void f();\n}\n"));
  }
}
