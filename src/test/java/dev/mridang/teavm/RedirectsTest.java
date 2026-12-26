package dev.mridang.teavm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.teavm.model.BasicBlock;
import org.teavm.model.ClassHolder;
import org.teavm.model.MethodDescriptor;
import org.teavm.model.MethodHolder;
import org.teavm.model.MethodReference;
import org.teavm.model.Program;
import org.teavm.model.ValueType;
import org.teavm.model.instructions.ExitInstruction;
import org.teavm.model.instructions.InvocationType;
import org.teavm.model.instructions.InvokeInstruction;

class RedirectsTest {
  private static final MethodReference LINES =
      new MethodReference(
          "java.lang.String", MethodDescriptor.parse("lines()Ljava/util/stream/Stream;"));

  // The transformer does not read its context, so the tests pass none.
  @SuppressWarnings("NullAway")
  private static void transform(ClassHolder type) {
    new Redirects().transformClass(type, null);
  }

  private static InvokeInstruction callFrom(String className, MethodReference target) {
    Program program = new Program();
    InvokeInstruction call = new InvokeInstruction();
    call.setType(InvocationType.VIRTUAL);
    call.setInstance(program.createVariable());
    call.setMethod(target);
    BasicBlock block = program.createBasicBlock();
    block.add(call);
    MethodHolder method = new MethodHolder("run", ValueType.VOID);
    method.setProgram(program);
    ClassHolder type = new ClassHolder(className);
    type.addMethod(method);
    transform(type);
    return call;
  }

  @Test
  void redirectsMissingJdkCallsToTheShim() {
    InvokeInstruction call = callFrom("example.Caller", LINES);
    assertEquals("dev.mridang.dprint.Shim", call.getMethod().getClassName());
    assertNull(call.getInstance());
    assertEquals(1, call.getArguments().size());
  }

  @Test
  void leavesTheClassLibraryUnchanged() {
    assertEquals(LINES, callFrom("java.util.Caller", LINES).getMethod());
  }

  @Test
  void stubsCompilerMethodsThatUseTheFileSystem() {
    Program program = new Program();
    InvokeInstruction call = new InvokeInstruction();
    call.setType(InvocationType.SPECIAL);
    call.setMethod(new MethodReference("java.nio.file.Files", MethodDescriptor.parse("run()V")));
    program.createBasicBlock().add(call);
    MethodHolder method = new MethodHolder("run", ValueType.VOID);
    method.setProgram(program);
    ClassHolder type = new ClassHolder("com.sun.tools.javac.Example");
    type.addMethod(method);
    transform(type);
    assertEquals(
        ExitInstruction.class,
        method.getProgram().basicBlockAt(0).getFirstInstruction().getClass());
  }

  @Test
  void replacesWeakReferencesWithStrongOnes() {
    ClassHolder type = new ClassHolder("example.Cache");
    type.setParent("java.lang.ref.WeakReference");
    transform(type);
    assertEquals("dev.mridang.dprint.StrongReference", type.getParent());
  }
}
