import com.sun.source.util.JavacTask;
import javax.tools.*;
import java.io.File;
import java.util.*;
import java.nio.file.*;

/** Syntax validation only. Does not replace Android compilation or device testing. */
public class ParseJava {
    public static void main(String[] args) throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        List<File> files = new ArrayList<>();
        try (var paths = Files.walk(Path.of("app/src/main/java"))) {
            paths.filter(p -> p.toString().endsWith(".java")).forEach(p -> files.add(p.toFile()));
        }
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(diagnostics, null, null)) {
            JavacTask task = (JavacTask) compiler.getTask(null, manager, diagnostics, List.of("-proc:none"), null, manager.getJavaFileObjectsFromFiles(files));
            task.parse();
            boolean failed = false;
            for (Diagnostic<?> diagnostic : diagnostics.getDiagnostics()) {
                if (diagnostic.getKind() == Diagnostic.Kind.ERROR) { System.err.println(diagnostic); failed = true; }
            }
            if (failed) throw new Exception("Java syntax validation failed");
            System.out.println("Java syntax parsed: " + files.size() + " files. Android SDK compilation still required.");
        }
    }
}
