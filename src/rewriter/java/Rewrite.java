import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import jdk.internal.org.objectweb.asm.*;
import jdk.internal.org.objectweb.asm.tree.*;

/** Usage: Rewrite outDir input... (jars or class dirs). Writes patched classes under outDir. */
public class Rewrite {
  record Key(String owner, String name, String desc) {}

  static final Map<Key, String[]> CALLS = new HashMap<>();

  static {
    CALLS.put(
        new Key("java/lang/String", "lines", "()Ljava/util/stream/Stream;"),
        new String[] {"lines", "(Ljava/lang/String;)Ljava/util/stream/Stream;"});
    CALLS.put(
        new Key("java/lang/String", "stripIndent", "()Ljava/lang/String;"),
        new String[] {"stripIndent", "(Ljava/lang/String;)Ljava/lang/String;"});
    CALLS.put(
        new Key("java/lang/String", "translateEscapes", "()Ljava/lang/String;"),
        new String[] {"translateEscapes", "(Ljava/lang/String;)Ljava/lang/String;"});
    CALLS.put(
        new Key("java/lang/StringBuilder", "repeat", "(II)Ljava/lang/StringBuilder;"),
        new String[] {"repeat", "(Ljava/lang/StringBuilder;II)Ljava/lang/StringBuilder;"});
    CALLS.put(
        new Key("java/io/UncheckedIOException", "getCause", "()Ljava/io/IOException;"),
        new String[] {"cause", "(Ljava/io/UncheckedIOException;)Ljava/io/IOException;"});
    CALLS.put(new Key("java/lang/System", "exit", "(I)V"), new String[] {"exit", "(I)V"});
    CALLS.put(new Key("java/lang/Integer", "min", "(II)I"), new String[] {"min", "(II)I"});
    CALLS.put(
        new Key("java/util/SortedMap", "clear", "()V"),
        new String[] {"clearView", "(Ljava/util/Map;)V"});
    CALLS.put(
        new Key("java/util/NavigableMap", "clear", "()V"),
        new String[] {"clearView", "(Ljava/util/Map;)V"});
    CALLS.put(
        new Key("java/util/stream/Collectors", "joining", "()Ljava/util/stream/Collector;"),
        new String[] {"joining", "()Ljava/util/stream/Collector;"});
    CALLS.put(
        new Key(
            "java/util/stream/Collectors",
            "joining",
            "(Ljava/lang/CharSequence;)Ljava/util/stream/Collector;"),
        new String[] {"joining", "(Ljava/lang/CharSequence;)Ljava/util/stream/Collector;"});
    CALLS.put(
        new Key(
            "java/util/stream/Collectors",
            "joining",
            "(Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Ljava/util/stream/Collector;"),
        new String[] {
          "joining",
          "(Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Ljava/util/stream/Collector;"
        });
    CALLS.put(
        new Key(
            "java/util/Spliterators", "iterator", "(Ljava/util/Spliterator;)Ljava/util/Iterator;"),
        new String[] {"iterator", "(Ljava/util/Spliterator;)Ljava/util/Iterator;"});
  }

  static final Set<String> STUB_EMPTY =
      new HashSet<>(List.of("com/sun/tools/javac/util/RawDiagnosticFormatter.formatDiagnostic"));

  static final String[] BAD = {"java/nio/file/", "java/text/BreakIterator"};

  static boolean bad(String s) {
    if (s == null) return false;
    for (String b : BAD) if (s.contains(b)) return true;
    return false;
  }

  static boolean touchesBad(MethodNode m) {
    if (bad(m.desc)) return true;
    for (AbstractInsnNode i : m.instructions) {
      if (i instanceof MethodInsnNode x && (bad(x.owner) || bad(x.desc))) return true;
      if (i instanceof FieldInsnNode x && (bad(x.owner) || bad(x.desc))) return true;
      if (i instanceof TypeInsnNode x && bad(x.desc)) return true;
      if (i instanceof LdcInsnNode x && x.cst instanceof Type t && bad(t.getDescriptor()))
        return true;
      if (i instanceof InvokeDynamicInsnNode x && bad(x.desc)) return true;
    }
    return false;
  }

  static void stub(MethodNode m) {
    m.instructions.clear();
    m.tryCatchBlocks.clear();
    m.localVariables = null;
    InsnList l = m.instructions;
    Type r = Type.getReturnType(m.desc);
    switch (r.getSort()) {
      case Type.VOID -> l.add(new InsnNode(Opcodes.RETURN));
      case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> {
        l.add(new InsnNode(Opcodes.ICONST_0));
        l.add(new InsnNode(Opcodes.IRETURN));
      }
      case Type.LONG -> {
        l.add(new InsnNode(Opcodes.LCONST_0));
        l.add(new InsnNode(Opcodes.LRETURN));
      }
      case Type.FLOAT -> {
        l.add(new InsnNode(Opcodes.FCONST_0));
        l.add(new InsnNode(Opcodes.FRETURN));
      }
      case Type.DOUBLE -> {
        l.add(new InsnNode(Opcodes.DCONST_0));
        l.add(new InsnNode(Opcodes.DRETURN));
      }
      default -> {
        l.add(new InsnNode(Opcodes.ACONST_NULL));
        l.add(new InsnNode(Opcodes.ARETURN));
      }
    }
    m.maxStack = 2;
    m.maxLocals = Type.getArgumentsAndReturnSizes(m.desc) >> 2;
  }

  static byte[] patch(byte[] in, String entry) {
    ClassNode cn = new ClassNode();
    new ClassReader(in).accept(cn, 0);
    if (cn.name.startsWith("shim/")) return in;
    boolean changed = false;
    for (MethodNode m : cn.methods) {
      if (cn.name.equals("javax/lang/model/SourceVersion") && m.name.equals("getLatestSupported")) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        m.instructions.add(
            new FieldInsnNode(Opcodes.GETSTATIC, cn.name, "RELEASE_21", "L" + cn.name + ";"));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        changed = true;
        continue;
      }
      if (cn.name.equals("org/commonmark/internal/util/Html5Entities")
          && m.name.equals("readEntities")) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, "java/util/HashMap"));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(
            new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        changed = true;
        continue;
      }
      if (cn.name.equals("com/sun/tools/javac/code/ClassFinder")
          && m.name.equals("fillIn")
          && m.desc.endsWith(")V")
          && !m.desc.contains("Location")) {
        stub(m);
        changed = true;
        continue;
      }
      if (cn.name.equals("com/sun/tools/javac/util/JavacMessages")
          && m.name.equals("getLocalizedString")
          && m.desc.startsWith("(Lcom/sun/tools/javac/util/List;Ljava/lang/String;")) {
        // Without the message bundles, report the message key.
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        changed = true;
        continue;
      }
      if (cn.name.equals("com/sun/tools/javac/util/JavacMessages") && m.name.equals("getBundles")) {
        stub(m);
        changed = true;
        continue;
      }
      if (cn.name.equals("com/sun/tools/javac/util/JavacMessages")
          && m.name.equals("setCurrentLocale")) {
        stub(m);
        changed = true;
        continue;
      }
      if (cn.name.equals("com/google/common/base/Throwables")
          && (m.name.equals("getJLA")
              || m.name.equals("getGetMethod")
              || m.name.equals("getSizeMethod"))) {
        stub(m);
        changed = true;
        continue;
      }
      if (m.desc.endsWith(")Ljava/lang/String;") && STUB_EMPTY.contains(cn.name + "." + m.name)) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        m.instructions.add(new LdcInsnNode(""));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        changed = true;
        continue;
      }
      if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) continue;
      if (cn.name.startsWith("com/sun/tools/javac/") && touchesBad(m)) {
        stub(m);
        changed = true;
        continue;
      }
      for (AbstractInsnNode i : m.instructions) {
        if (i instanceof MethodInsnNode x) {
          String[] t = CALLS.get(new Key(x.owner, x.name, x.desc));
          if (t != null) {
            x.setOpcode(Opcodes.INVOKESTATIC);
            x.owner = "dev/mridang/dprint/Shim";
            x.name = t[0];
            x.desc = t[1];
            x.itf = false;
            changed = true;
          }
        }
      }
    }
    if (!changed) return in;
    ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
    cn.accept(cw);
    return cw.toByteArray();
  }

  public static void main(String[] a) throws Exception {
    Path out = Path.of(a[0]);
    for (int k = 1; k < a.length; k++) {
      if (a[k].startsWith("jrt:")) {
        Path root =
            FileSystems.getFileSystem(java.net.URI.create("jrt:/"))
                .getPath("/modules/" + a[k].substring(4));
        try (var s = Files.walk(root)) {
          for (Path p : (Iterable<Path>) s::iterator) {
            if (!Files.isRegularFile(p) || p.getFileName().toString().equals("module-info.class"))
              continue;
            Path dst = out.resolve(root.relativize(p).toString());
            Files.createDirectories(dst.getParent());
            byte[] b = Files.readAllBytes(p);
            Files.write(dst, p.toString().endsWith(".class") ? patch(b, p.toString()) : b);
          }
        }
        continue;
      }
      Path in = Path.of(a[k]);
      if (Files.isDirectory(in)) {
        try (var s = Files.walk(in)) {
          for (Path p : (Iterable<Path>) s::iterator) {
            if (!Files.isRegularFile(p)) continue;
            Path dst = out.resolve(in.relativize(p).toString());
            Files.createDirectories(dst.getParent());
            byte[] b = Files.readAllBytes(p);
            Files.write(dst, p.toString().endsWith(".class") ? patch(b, p.toString()) : b);
          }
        }
      } else {
        try (JarFile jf = new JarFile(in.toFile())) {
          for (JarEntry e : Collections.list(jf.entries())) {
            if (e.isDirectory() || e.getName().startsWith("META-INF/")) continue;
            Path dst = out.resolve(e.getName());
            Files.createDirectories(dst.getParent());
            byte[] b = jf.getInputStream(e).readAllBytes();
            Files.write(dst, e.getName().endsWith(".class") ? patch(b, e.getName()) : b);
          }
        }
      }
    }
  }
}
