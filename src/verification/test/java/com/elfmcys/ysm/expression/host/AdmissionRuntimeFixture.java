package com.elfmcys.ysm.expression.host;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarFile;
import javax.tools.ToolProvider;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;

/** Plain-JVM checker and independent JAR discovery fixtures, not evidence of an actual Fabric client. */
public final class AdmissionRuntimeFixture {
    private AdmissionRuntimeFixture() {}

    public record ModFile(Path path, Set<String> owners, List<MolangExtensions.DeclarationRef> declarations) {
        public ModFile {
            owners = Set.copyOf(owners);
            declarations = List.copyOf(declarations);
        }
    }

    public static List<MolangExtensions.Source> discover(List<ModFile> files, ClassLoader loader) {
        var sources = new ArrayList<MolangExtensions.Source>();
        for (var file : files) {
            sources.add(new MolangExtensions.Source(
                file.path().toString(), new TreeSet<>(file.owners()), file.declarations().stream()
                    .sorted(Comparator.comparing(MolangExtensions.DeclarationRef::className)).toList(),
                loader, file.path()));
        }
        return List.copyOf(sources);
    }

    public static ModFile scan(Path path, String owner) throws IOException {
        return scan(path, List.of(owner));
    }

    public static ModFile scan(Path path, List<String> owners) throws IOException {
        var declarations = new ArrayList<MolangExtensions.DeclarationRef>();
        try (var jar = new JarFile(path.toFile())) {
            for (var entry : Collections.list(jar.entries())) {
                if (!entry.getName().endsWith(".class")) {
                    continue;
                }
                try (var input = jar.getInputStream(entry)) {
                    new ClassReader(input).accept(new ClassVisitor(Opcodes.ASM9) {
                        private String name;

                        @Override
                        public void visit(int version, int access, String internalName, String signature, String parent,
                            String[] interfaces) {
                            name = internalName;
                        }

                        @Override
                        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                            if (!descriptor.equals("Lcom/elfmcys/ysm/api/annotation/YsmEntityComponent;")) {
                                return null;
                            }
                            Map<String, Object> values = new HashMap<>();
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public void visit(String key, Object value) {
                                    values.put(key, value);
                                }

                                @Override
                                public void visitEnd() {
                                    declarations.add(new MolangExtensions.DeclarationRef(name.replace('/', '.'),
                                        String.valueOf(values.get("value")),
                                        String.valueOf(values.getOrDefault("modId", ""))));
                                }
                            };
                        }
                    }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
            }
        }
        return new ModFile(path, new TreeSet<>(owners), declarations);
    }

    public static Path optionalClasses(Path directory) throws Exception {
        var sources = Files.createDirectories(directory.resolve("sources"));
        var output = Files.createDirectories(directory.resolve("parcool-curios"));
        var definitions = java.util.Map.of("com/alrex/parcool/common/capability/Parkourability",
            "package com.alrex.parcool.common.capability; public interface Parkourability {}",
            "top/theillusivec4/curios/api/CuriosApi",
            "package top.theillusivec4.curios.api; public final class CuriosApi {}");
        var arguments = new java.util.ArrayList<String>(
            java.util.List.of("--release", "17", "-proc:none", "-d", output.toString()));
        for (var entry : definitions.entrySet()) {
            var file = sources.resolve(entry.getKey() + ".java");
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
            arguments.add(file.toString());
        }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, arguments.toArray(String[]::new)) != 0)
            throw new AssertionError("optional capability fixture compilation failed");
        return output;
    }

    public static Path classes(Path directory) throws Exception {
        Path source = Files.createDirectories(directory.resolve("sources"));
        Path output = Files.createDirectories(directory.resolve("classes"));
        var definitions = java.util.Map.of("com/elfmcys/ysm/YesSteveModel",
            "package com.elfmcys.ysm; public final class YesSteveModel {public static final org.apache.logging.log4j.Logger LOGGER=org.apache.logging.log4j.LogManager.getLogger(\"ysm-fixture\");public static boolean isAvailable(){return true;}}",
            "net/fabricmc/loader/api/FabricLoader",
            "package net.fabricmc.loader.api; public interface FabricLoader {String environment=\"CLIENT\";static FabricLoader getInstance(){return new FabricLoader(){public Object getEnvironmentType(){return environment;}public boolean isModLoaded(String id){return true;}public java.util.Optional<ModContainer> getModContainer(String id){return java.util.Optional.empty();}};}Object getEnvironmentType();boolean isModLoaded(String id);java.util.Optional<ModContainer> getModContainer(String id);}");
        var arguments = new java.util.ArrayList<String>(
            java.util.List.of("--release", "17", "-proc:none", "-d", output.toString()));
        for (var entry : definitions.entrySet()) {
            Path file = source.resolve(entry.getKey() + ".java");
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
            arguments.add(file.toString());
        }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, arguments.toArray(String[]::new)) != 0)
            throw new AssertionError("checker fixture compilation failed");
        return output;
    }
}
