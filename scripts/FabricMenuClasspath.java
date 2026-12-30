import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.impl.lib.classtweaker.api.ClassTweaker;
import net.fabricmc.loader.impl.lib.classtweaker.api.ClassTweakerReader;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** Let javac see the same public menu factories Fabric exposes at runtime. */
class FabricMenuClasspath {
    public static void main(String[] args) throws Exception {
        var loader = FabricMenuClasspath.class.getClassLoader();
        var rules = ClassTweaker.newInstance();
        try (var input = loader.getResourceAsStream("fabric-menu-api-v1.classtweaker")) {
            ClassTweakerReader.create(rules).read(input.readAllBytes(), "official");
        }
        for (String target : rules.getTargets()) {
            String resource = target.replace('.', '/') + ".class";
            try (var input = loader.getResourceAsStream(resource)) {
                var reader = new ClassReader(input);
                var writer = new ClassWriter(reader, 0);
                reader.accept(rules.createClassVisitor(Opcodes.ASM9, writer, null), 0);
                var destination = Path.of(args[0], resource);
                Files.createDirectories(destination.getParent());
                Files.write(destination, writer.toByteArray());
            }
        }
    }
}
