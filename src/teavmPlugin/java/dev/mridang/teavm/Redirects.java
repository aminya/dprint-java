package dev.mridang.teavm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.teavm.model.BasicBlock;
import org.teavm.model.ClassHolder;
import org.teavm.model.ClassHolderTransformer;
import org.teavm.model.ClassHolderTransformerContext;
import org.teavm.model.ElementModifier;
import org.teavm.model.FieldReference;
import org.teavm.model.Instruction;
import org.teavm.model.MethodDescriptor;
import org.teavm.model.MethodHolder;
import org.teavm.model.MethodReference;
import org.teavm.model.Program;
import org.teavm.model.ValueType;
import org.teavm.model.Variable;
import org.teavm.model.instructions.CastInstruction;
import org.teavm.model.instructions.ClassConstantInstruction;
import org.teavm.model.instructions.ConstructInstruction;
import org.teavm.model.instructions.DoubleConstantInstruction;
import org.teavm.model.instructions.ExitInstruction;
import org.teavm.model.instructions.FloatConstantInstruction;
import org.teavm.model.instructions.GetFieldInstruction;
import org.teavm.model.instructions.IntegerConstantInstruction;
import org.teavm.model.instructions.InvocationType;
import org.teavm.model.instructions.InvokeInstruction;
import org.teavm.model.instructions.IsInstanceInstruction;
import org.teavm.model.instructions.LongConstantInstruction;
import org.teavm.model.instructions.NullConstantInstruction;
import org.teavm.model.instructions.PutFieldInstruction;
import org.teavm.model.instructions.StringConstantInstruction;
import org.teavm.vm.spi.TeaVMHost;
import org.teavm.vm.spi.TeaVMPlugin;

/**
 * A TeaVM compiler plugin that adapts the classes TeaVM compiles. It redirects JDK calls that
 * TeaVM's class library lacks to the plugin's {@code Shim}, and empties the methods of the Java
 * compiler that need files or other things that WebAssembly does not have.
 */
public final class Redirects implements TeaVMPlugin, ClassHolderTransformer {
  private static final String SHIM = "dev.mridang.dprint.Shim";
  private static final String JAVAC = "com.sun.tools.javac.";
  private static final String WEAK = "java.lang.ref.WeakReference";
  private static final String STRONG = "dev.mridang.dprint.StrongReference";
  private static final Map<String, String> CALLS = new HashMap<>();

  static {
    String string = "java.lang.String";
    redirectCall(
        string,
        "lines()Ljava/util/stream/Stream;",
        "lines(Ljava/lang/String;)Ljava/util/stream/Stream;");
    redirectCall(
        string,
        "stripIndent()Ljava/lang/String;",
        "stripIndent(Ljava/lang/String;)Ljava/lang/String;");
    redirectCall(
        string,
        "translateEscapes()Ljava/lang/String;",
        "translateEscapes(Ljava/lang/String;)Ljava/lang/String;");
    redirectCall(
        "java.lang.StringBuilder",
        "repeat(II)Ljava/lang/StringBuilder;",
        "repeat(Ljava/lang/StringBuilder;II)Ljava/lang/StringBuilder;");
    redirectCall(
        "java.io.UncheckedIOException",
        "getCause()Ljava/io/IOException;",
        "cause(Ljava/io/UncheckedIOException;)Ljava/io/IOException;");
    redirectCall("java.lang.System", "exit(I)V", "exit(I)V");
    redirectCall("java.lang.Integer", "min(II)I", "min(II)I");
    redirectCall("java.util.SortedMap", "clear()V", "clearView(Ljava/util/Map;)V");
    redirectCall("java.util.NavigableMap", "clear()V", "clearView(Ljava/util/Map;)V");
    redirectStatic("java.util.stream.Collectors", "joining()Ljava/util/stream/Collector;");
    redirectStatic(
        "java.util.stream.Collectors",
        "joining(Ljava/lang/CharSequence;)Ljava/util/stream/Collector;");
    redirectStatic(
        "java.util.stream.Collectors",
        "joining(Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;)"
            + "Ljava/util/stream/Collector;");
    redirectCall(
        "java.util.Spliterators",
        "iterator(Ljava/util/Spliterator;)Ljava/util/Iterator;",
        "iterator(Ljava/util/Spliterator;)Ljava/util/Iterator;");
  }

  private static void redirectCall(String owner, String method, String shimMethod) {
    CALLS.put(owner + "." + method, shimMethod);
  }

  private static void redirectStatic(String owner, String method) {
    redirectCall(owner, method, method);
  }

  @Override
  public void install(TeaVMHost host) {
    host.add(this);
  }

  @Override
  public void transformClass(ClassHolder cls, ClassHolderTransformerContext context) {
    String owner = cls.getName();
    if (WEAK.equals(cls.getParent())) {
      cls.setParent(STRONG);
    }
    for (MethodHolder method : cls.getMethods()) {
      useStrongReferences(method);
      if (owner.equals("java.lang.Math")
          && (method.getName().equals("ceil") || method.getName().equals("sqrt"))) {
        // TeaVM imports these from the host, and dprint supplies no imports.
        implementInShim(method);
      }
    }
    if (owner.equals(SHIM) || owner.startsWith("java.") || owner.startsWith("org.teavm.")) {
      return;
    }
    for (MethodHolder method : cls.getMethods()) {
      transformMethod(owner, method);
    }
  }

  /** Creates and calls {@code StrongReference} where the code names {@code WeakReference}. */
  private static void useStrongReferences(MethodHolder method) {
    Program program = method.getProgram();
    if (program == null) {
      return;
    }
    for (BasicBlock block : program.getBasicBlocks()) {
      for (Instruction instruction : block) {
        if (instruction instanceof ConstructInstruction construct
            && WEAK.equals(construct.getType())) {
          construct.setType(STRONG);
        } else if (instruction instanceof InvokeInstruction invoke
            && WEAK.equals(invoke.getMethod().getClassName())) {
          invoke.setMethod(new MethodReference(STRONG, invoke.getMethod().getDescriptor()));
        }
      }
    }
  }

  private static void transformMethod(String owner, MethodHolder method) {
    String name = method.getName();
    String signature = method.getDescriptor().toString();
    ValueType result = method.getResultType();
    if (owner.equals("javax.lang.model.SourceVersion") && name.equals("getLatestSupported")) {
      returnLatestRelease(method, owner);
    } else if (owner.equals("org.commonmark.internal.util.Html5Entities")
        && name.equals("readEntities")) {
      returnEmptyMap(method);
    } else if (owner.equals(JAVAC + "util.JavacMessages")
        && signature.startsWith(
            "getLocalizedString(Lcom/sun/tools/javac/util/List;Ljava/lang/String;")) {
      // Without the message bundles, report the message key.
      returnArgument(method, 1);
    } else if (owner.equals(JAVAC + "util.RawDiagnosticFormatter")
        && name.equals("formatDiagnostic")
        && result.isObject(String.class)) {
      returnEmptyString(method);
    } else if (isUnsupported(owner, method)) {
      stub(method);
    } else {
      Program program = method.getProgram();
      if (program == null) {
        return;
      }
      if (owner.startsWith(JAVAC) && usesUnsupported(method, program)) {
        stub(method);
      } else {
        redirect(program);
      }
    }
  }

  private static boolean isUnsupported(String owner, MethodHolder method) {
    String name = method.getName();
    if (owner.equals(JAVAC + "code.ClassFinder")) {
      return name.equals("fillIn")
          && method.getResultType() == ValueType.VOID
          && !method.getDescriptor().toString().contains("Location");
    }
    if (owner.equals(JAVAC + "util.JavacMessages")) {
      return name.equals("getBundles") || name.equals("setCurrentLocale");
    }
    return owner.equals("com.google.common.base.Throwables")
        && (name.equals("getJLA") || name.equals("getGetMethod") || name.equals("getSizeMethod"));
  }

  private static boolean mentionsUnsupported(Object reference) {
    String text = String.valueOf(reference).replace('.', '/');
    return text.contains("java/nio/file/") || text.contains("java/text/BreakIterator");
  }

  private static boolean usesUnsupported(MethodHolder method, Program program) {
    if (mentionsUnsupported(method.getDescriptor())) {
      return true;
    }
    for (BasicBlock block : program.getBasicBlocks()) {
      for (Instruction instruction : block) {
        if (usesUnsupported(instruction)) {
          return true;
        }
      }
    }
    return false;
  }

  private static boolean usesUnsupported(Instruction instruction) {
    if (instruction instanceof InvokeInstruction invoke) {
      return mentionsUnsupported(invoke.getMethod());
    }
    if (instruction instanceof GetFieldInstruction get) {
      return mentionsUnsupported(get.getField()) || mentionsUnsupported(get.getFieldType());
    }
    if (instruction instanceof PutFieldInstruction put) {
      return mentionsUnsupported(put.getField()) || mentionsUnsupported(put.getFieldType());
    }
    if (instruction instanceof ConstructInstruction construct) {
      return mentionsUnsupported(construct.getType());
    }
    if (instruction instanceof CastInstruction cast) {
      return mentionsUnsupported(cast.getTargetType());
    }
    if (instruction instanceof IsInstanceInstruction test) {
      return mentionsUnsupported(test.getType());
    }
    return instruction instanceof ClassConstantInstruction constant
        && mentionsUnsupported(constant.getConstant());
  }

  private static void redirect(Program program) {
    for (BasicBlock block : program.getBasicBlocks()) {
      for (Instruction instruction : block) {
        if (instruction instanceof InvokeInstruction invoke) {
          redirect(invoke);
        }
      }
    }
  }

  private static void redirect(InvokeInstruction invoke) {
    MethodReference target = invoke.getMethod();
    String shimMethod = CALLS.get(target.getClassName() + "." + target.getDescriptor());
    if (shimMethod == null) {
      return;
    }
    List<Variable> arguments = new ArrayList<>();
    Variable instance = invoke.getInstance();
    if (instance != null) {
      arguments.add(instance);
    }
    arguments.addAll(invoke.getArguments());
    invoke.setInstance(null);
    invoke.setType(InvocationType.SPECIAL);
    invoke.setArguments(arguments.toArray(new Variable[0]));
    invoke.setMethod(new MethodReference(SHIM, MethodDescriptor.parse(shimMethod)));
  }

  /** Replaces the body of a method with an empty one and returns its only block. */
  private static BasicBlock newBody(MethodHolder method) {
    Program program = new Program();
    for (int i = 0; i <= method.parameterCount(); i++) {
      program.createVariable();
    }
    BasicBlock block = program.createBasicBlock();
    method.getModifiers().remove(ElementModifier.NATIVE);
    method.setProgram(program);
    return block;
  }

  private static void returnValue(BasicBlock block, Variable value) {
    ExitInstruction exit = new ExitInstruction();
    exit.setValueToReturn(value);
    block.add(exit);
  }

  private static void stub(MethodHolder method) {
    if (method.hasModifier(ElementModifier.ABSTRACT)) {
      return;
    }
    BasicBlock block = newBody(method);
    ValueType result = method.getResultType();
    if (result == ValueType.VOID) {
      block.add(new ExitInstruction());
      return;
    }
    Variable value = block.getProgram().createVariable();
    block.add(zero(result, value));
    returnValue(block, value);
  }

  private static Instruction zero(ValueType type, Variable receiver) {
    if (type == ValueType.LONG) {
      LongConstantInstruction constant = new LongConstantInstruction();
      constant.setReceiver(receiver);
      return constant;
    }
    if (type == ValueType.FLOAT) {
      FloatConstantInstruction constant = new FloatConstantInstruction();
      constant.setReceiver(receiver);
      return constant;
    }
    if (type == ValueType.DOUBLE) {
      DoubleConstantInstruction constant = new DoubleConstantInstruction();
      constant.setReceiver(receiver);
      return constant;
    }
    if (type instanceof ValueType.Primitive) {
      IntegerConstantInstruction constant = new IntegerConstantInstruction();
      constant.setReceiver(receiver);
      return constant;
    }
    NullConstantInstruction constant = new NullConstantInstruction();
    constant.setReceiver(receiver);
    return constant;
  }

  private static void returnArgument(MethodHolder method, int position) {
    BasicBlock block = newBody(method);
    returnValue(block, block.getProgram().variableAt(position));
  }

  private static void returnEmptyString(MethodHolder method) {
    BasicBlock block = newBody(method);
    Variable value = block.getProgram().createVariable();
    StringConstantInstruction constant = new StringConstantInstruction();
    constant.setConstant("");
    constant.setReceiver(value);
    block.add(constant);
    returnValue(block, value);
  }

  private static void returnLatestRelease(MethodHolder method, String owner) {
    BasicBlock block = newBody(method);
    Variable value = block.getProgram().createVariable();
    GetFieldInstruction get = new GetFieldInstruction();
    get.setField(new FieldReference(owner, "RELEASE_21"));
    get.setFieldType(ValueType.object(owner));
    get.setReceiver(value);
    block.add(get);
    returnValue(block, value);
  }

  private static void returnEmptyMap(MethodHolder method) {
    BasicBlock block = newBody(method);
    Variable map = block.getProgram().createVariable();
    ConstructInstruction construct = new ConstructInstruction();
    construct.setType("java.util.HashMap");
    construct.setReceiver(map);
    block.add(construct);
    InvokeInstruction initialize = new InvokeInstruction();
    initialize.setType(InvocationType.SPECIAL);
    initialize.setInstance(map);
    initialize.setMethod(new MethodReference("java.util.HashMap", "<init>", ValueType.VOID));
    block.add(initialize);
    returnValue(block, map);
  }

  /** Gives a method that TeaVM imports from the host a body that calls the shim. */
  private static void implementInShim(MethodHolder method) {
    method.getAnnotations().remove("org.teavm.interop.Import");
    method.getModifiers().remove(ElementModifier.NATIVE);
    Program program = new Program();
    program.createVariable();
    Variable argument = program.createVariable();
    Variable value = program.createVariable();
    InvokeInstruction invoke = new InvokeInstruction();
    invoke.setType(InvocationType.SPECIAL);
    invoke.setMethod(new MethodReference(SHIM, MethodDescriptor.parse(method.getName() + "(D)D")));
    invoke.setArguments(argument);
    invoke.setReceiver(value);
    ExitInstruction exit = new ExitInstruction();
    exit.setValueToReturn(value);
    BasicBlock block = program.createBasicBlock();
    block.add(invoke);
    block.add(exit);
    method.setProgram(program);
  }
}
