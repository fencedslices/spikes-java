package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checkout's compile class path holds payment's events module, not payment's implementation module. */
class CheckoutCompileFenceTest {

    private final String classpath = Objects.requireNonNull(System.getProperty("slice.compile.classpath"),
            "slice.compile.classpath is set by the build");

    @TempDir
    Path dir;

    @Test
    void paymentsEventCompilesButPaymentsListenerDoesNot() throws Exception {
        assertThat(compile("UsesEvent", "import example.shop.paymentevents.PaymentFailed; class UsesEvent { PaymentFailed event; }"))
                .isEmpty();
        assertThat(compile("UsesPayment", "import example.shop.payment.internal.PaymentListener; class UsesPayment { PaymentListener payment; }"))
                .contains("package example.shop.payment.internal does not exist");
    }

    /** Compiles one class with the JDK's compiler against checkout's compile class path; returns the errors. */
    private List<String> compile(String name, String source) throws Exception {
        var file = Files.writeString(dir.resolve(name + ".java"), source);
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var files = compiler.getStandardFileManager(diagnostics, null, null)) {
            compiler.getTask(null, files, diagnostics, List.of("-classpath", classpath, "-d", dir.toString()),
                    null, files.getJavaFileObjects(file)).call();
        }
        return diagnostics.getDiagnostics().stream().map(d -> d.getMessage(Locale.ENGLISH)).toList();
    }
}
