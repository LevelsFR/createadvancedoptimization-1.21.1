package net.levelsfr.createadvancedoptimization.diagnostics.profiler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Builds the benchmark control from the exact candidate bytes. */
public final class ProfilerControlJar {

    private static final String MOD = "net/levelsfr/createadvancedoptimization/";
    private static final String MANAGER = MOD + "diagnostics/profiler/CreateProfilerManager";
    private static final String WRAP_METHOD = "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;";

    public static void main(String[] args) throws IOException {
        Path output = Path.of(args[1]);
        Files.createDirectories(output.getParent());
        var tool = new ProfilerControlJar();
        try (var source = new JarFile(args[0]); var target = new JarOutputStream(Files.newOutputStream(output))) {
            for (var entries = source.entries(); entries.hasMoreElements();) {
                var entry = entries.nextElement();
                target.putNextEntry(new JarEntry(entry.getName()));
                if (!entry.isDirectory()) {
                    try (var stream = source.getInputStream(entry)) {
                        byte[] bytes = stream.readAllBytes();
                        target.write(entry.getName().startsWith(MOD) && entry.getName().endsWith(".class")
                            ? tool.withoutHooks(bytes) : bytes);
                    }
                }
                target.closeEntry();
            }
        }
        // javac can emit the same finally block at multiple return sites.
        if (tool.wrappers != 26 || tool.calls < 7) {
            throw new IllegalStateException("Unexpected profiler hooks: " + tool.wrappers + " wrappers, " + tool.calls + " calls");
        }
        System.out.printf("Profiler control: removed %d wrappers and %d direct calls%n", tool.wrappers, tool.calls);
    }

    private int wrappers;
    private int calls;

    private byte[] withoutHooks(byte[] bytes) {
        ClassNode clazz = new ClassNode();
        new ClassReader(bytes).accept(clazz, 0);
        int originalMethods = clazz.methods.size();
        if (clazz.name.startsWith(MOD + "mixin/")) {
            clazz.methods.removeIf(method -> method.name.startsWith("cao$profile")
                && (hasWrapMethod(method.visibleAnnotations) || hasWrapMethod(method.invisibleAnnotations)));
        }
        int removed = originalMethods - clazz.methods.size();
        wrappers += removed;
        int replaced = 0;
        if (clazz.name.equals(MOD + "event/ServerEvents") || clazz.name.equals(MOD + "optimization/spout/SpoutRecipeLookupOptimizer")) {
            for (var method : clazz.methods) {
                for (var instruction : method.instructions.toArray()) {
                    if (instruction instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC
                            && call.owner.equals(MANAGER) && replace(method.instructions, call)) {
                        replaced++;
                    }
                }
            }
        }
        calls += replaced;
        if (removed == 0 && replaced == 0) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(0);
        clazz.accept(writer);
        return writer.toByteArray();
    }

    private static boolean hasWrapMethod(List<AnnotationNode> annotations) {
        return annotations != null && annotations.stream().anyMatch(annotation -> annotation.desc.equals(WRAP_METHOD));
    }

    private static boolean replace(InsnList instructions, MethodInsnNode call) {
        switch (call.name) {
            case "begin", "shouldAutoStop" -> {
                instructions.insertBefore(call, new InsnNode(Opcodes.POP));
                instructions.set(call, new InsnNode(Opcodes.ICONST_0));
            }
            case "end" -> instructions.set(call, new InsnNode(Opcodes.POP2));
            case "onServerTickStart", "onServerTickEnd" -> instructions.set(call, new InsnNode(Opcodes.POP));
            default -> { return false; }
        }
        return true;
    }
}
