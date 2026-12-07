package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Payment started alone, as runAlone starts it: its test application's main method in a JVM of its own. */
class StartsAloneTest {

    @TempDir
    Path dir;

    @Test
    void migratesStartsAndExits() throws Exception {
        var log = dir.resolve("payment.log");
        var app = new ProcessBuilder(List.of(
                ProcessHandle.current().info().command().orElseThrow(),
                "-cp", System.getProperty("java.class.path"),
                "example.shop.TestPaymentApplication",
                "--spring.modulith.moments.enabled=false", "--spring.task.execution.pool.keep-alive=1s"))
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertThat(app.waitFor(60, TimeUnit.SECONDS)).as("exited within 60 s").isTrue();
            var output = Files.readString(log);
            assertThat(app.exitValue()).as(output).isZero();
            assertThat(output).contains(
                    "Migrating schema \"public\" to version \"1 - event publication\"",
                    "Migrating schema \"public\" to version \"1 - payment charge\"",
                    "Started TestPaymentApplication");
        } finally {
            app.destroyForcibly();
        }
    }
}
