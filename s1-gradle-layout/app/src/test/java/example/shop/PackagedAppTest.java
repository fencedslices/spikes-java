package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The packaged application, started with java -jar in its own JVM. */
class PackagedAppTest {

    @TempDir
    Path dir;

    @Test
    void findsTheModulesAndExitsWithMomentsOffAndAShortExecutorKeepAlive() throws Exception {
        var app = start(dir.resolve("exits.log"), "--spring.modulith.runtime.verification-enabled=true",
                "--spring.modulith.moments.enabled=false", "--spring.task.execution.pool.keep-alive=1s");
        try {
            assertThat(app.waitFor(30, TimeUnit.SECONDS)).as("exited within 30 s").isTrue();
            var log = Files.readString(dir.resolve("exits.log"));
            assertThat(app.exitValue()).as(log).isZero();
            assertThat(log).contains("application module verification completed successfully",
                    "Runtime module: checkout", "Runtime module: payment", "Runtime module: shipping");
        } finally {
            app.destroyForcibly();
        }
    }

    @Test
    void doesNotExitByItselfWithTheDefaults() throws Exception {
        var app = start(dir.resolve("default.log"));
        try {
            assertThat(app.waitFor(20, TimeUnit.SECONDS)).as("still running after 20 s").isFalse();
            assertThat(Files.readString(dir.resolve("default.log"))).contains("Started ShopApplication");
        } finally {
            app.destroyForcibly();
        }
    }

    @Test
    void carriesTheSlicesAsNestedJars() throws IOException {
        try (var jar = new JarFile(System.getProperty("app.jar"))) {
            assertThat(jar.stream().map(JarEntry::getName)).contains(
                    "BOOT-INF/lib/checkout.jar", "BOOT-INF/lib/payment.jar", "BOOT-INF/lib/shipping.jar");
        }
    }

    private static Process start(Path log, String... args) throws IOException {
        List<String> command = new ArrayList<>(List.of(
                ProcessHandle.current().info().command().orElseThrow(), "-jar", System.getProperty("app.jar")));
        command.addAll(List.of(args));
        return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
    }
}
