package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Payment's compile class path holds checkout's API module, not checkout's implementation. */
class CompileFenceTest {

    @TempDir
    Path dir;

    @Test
    void checkoutsEventCompilesButItsImplementationDoesNot() throws Exception {
        assertThat(compile("ProbeApi", "class ProbeApi { example.shop.checkout.OrderPlaced event; }")).isEmpty();
        assertThat(compile("ProbeImpl", "class ProbeImpl { example.shop.checkout.internal.Checkout checkout; }"))
                .anySatisfy(message -> assertThat(message)
                        .contains("package example.shop.checkout.internal does not exist"));
    }

    /** Compiles one class with the JDK's compiler against payment's compile class path; returns the errors. */
    private List<String> compile(String name, String source) throws Exception {
        var file = Files.writeString(dir.resolve(name + ".java"), source);
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var files = compiler.getStandardFileManager(diagnostics, null, null)) {
            compiler.getTask(null, files, diagnostics,
                    List.of("-classpath", System.getProperty("payment.compile.classpath"), "-d", dir.toString()),
                    null, files.getJavaFileObjects(file)).call();
        }
        return diagnostics.getDiagnostics().stream().map(d -> d.getMessage(Locale.ENGLISH)).toList();
    }
}
