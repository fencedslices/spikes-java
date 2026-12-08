package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Payment started alone, as runAlone starts it: its test application's main method in a JVM of its own. */
class StartsAloneTest {

    @TempDir
    Path dir;

    Process app;

    @Test
    void migratesStartsAndExits() throws Exception {
        start();
        assertExits();
        assertThat(log()).contains(
                "Migrating schema \"public\" to version \"1 - event publication\"",
                "Migrating schema \"public\" to version \"1 - payment charge\"",
                "Started TestPaymentApplication");
    }

    @Test
    void aScheduledJobKeepsItRunning() throws Exception {
        start("--spring.main.sources=example.scheduling.SliceJob");
        Awaitility.await().atMost(Duration.ofSeconds(60)).until(() -> log().contains("Started TestPaymentApplication"));
        assertThat(app.waitFor(10, TimeUnit.SECONDS)).as("still running 10 s after the start").isFalse();
    }

    @Test
    void virtualThreadsLetItExitWithAScheduledJob() throws Exception {
        start("--spring.main.sources=example.scheduling.SliceJob", "--spring.threads.virtual.enabled=true");
        assertExits();
        assertThat(log()).contains("Started TestPaymentApplication");
    }

    @AfterEach
    void stop() {
        app.destroyForcibly();
    }

    private void start(String... more) throws Exception {
        var command = new ArrayList<>(List.of(
                ProcessHandle.current().info().command().orElseThrow(),
                "-cp", System.getProperty("java.class.path"),
                "example.shop.TestPaymentApplication",
                "--spring.modulith.moments.enabled=false", "--spring.task.execution.pool.keep-alive=1s"));
        command.addAll(List.of(more));
        app = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(dir.resolve("payment.log").toFile()).start();
    }

    private void assertExits() throws Exception {
        assertThat(app.waitFor(60, TimeUnit.SECONDS)).as("exited within 60 s").isTrue();
        assertThat(app.exitValue()).as(log()).isZero();
    }

    private String log() throws Exception {
        return Files.readString(dir.resolve("payment.log"));
    }
}
