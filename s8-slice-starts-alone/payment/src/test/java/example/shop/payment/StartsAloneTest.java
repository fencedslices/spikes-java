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

    static final String MOMENTS_OFF = "--spring.modulith.moments.enabled=false";
    static final String EXECUTOR_KEEP_ALIVE = "--spring.task.execution.pool.keep-alive=1s";
    static final String SLICE_JOB = "--spring.main.sources=example.scheduling.SliceJob";
    static final String VIRTUAL_THREADS = "--spring.threads.virtual.enabled=true";
    static final String SLICE_JOB_SCHEDULED = "scheduled task: example.scheduling.SliceJob.resubmit";

    @TempDir
    Path dir;

    Process app;

    @Test
    void migratesStartsAndExits() throws Exception {
        start(MOMENTS_OFF, EXECUTOR_KEEP_ALIVE);
        assertExits();
        assertThat(log()).contains(
                "Migrating schema \"public\" to version \"1 - event publication\"",
                "Migrating schema \"public\" to version \"1 - payment charge\"",
                "Started TestPaymentApplication");
    }

    @Test
    void aScheduledJobKeepsItRunning() throws Exception {
        start(MOMENTS_OFF, EXECUTOR_KEEP_ALIVE, SLICE_JOB);
        assertStillRunningAfterStart();
        assertThat(log()).contains(SLICE_JOB_SCHEDULED);
    }

    @Test
    void theSchedulersShutdownSettingsDoNotLetItExit() throws Exception {
        start(MOMENTS_OFF, EXECUTOR_KEEP_ALIVE, SLICE_JOB,
                "--spring.task.scheduling.shutdown.await-termination=true",
                "--spring.task.scheduling.shutdown.await-termination-period=1s");
        assertStillRunningAfterStart();
    }

    @Test
    void momentsKeepItRunningEvenOnVirtualThreads() throws Exception {
        start(VIRTUAL_THREADS);
        assertStillRunningAfterStart();
    }

    @Test
    void virtualThreadsLetItExitWithAScheduledJob() throws Exception {
        start(SLICE_JOB, VIRTUAL_THREADS);
        assertExits();
        assertThat(log()).contains("Started TestPaymentApplication", SLICE_JOB_SCHEDULED);
    }

    @AfterEach
    void stop() throws Exception {
        if (app != null) app.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
    }

    /** Starts payment alone with exactly these arguments, so a test can leave any of them out. */
    private void start(String... arguments) throws Exception {
        var command = new ArrayList<>(List.of(
                ProcessHandle.current().info().command().orElseThrow(),
                "-cp", System.getProperty("java.class.path"),
                "example.shop.TestPaymentApplication"));
        command.addAll(List.of(arguments));
        app = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(dir.resolve("payment.log").toFile()).start();
    }

    private void assertExits() throws Exception {
        assertThat(app.waitFor(60, TimeUnit.SECONDS)).as("exited within 60 s").isTrue();
        assertThat(app.exitValue()).as(log()).isZero();
    }

    private void assertStillRunningAfterStart() throws Exception {
        Awaitility.await().atMost(Duration.ofSeconds(60))
                .failFast("payment exited before it started", () -> assertThat(app.isAlive()).as(log()).isTrue())
                .until(() -> log().contains("Started TestPaymentApplication"));
        assertThat(app.waitFor(10, TimeUnit.SECONDS)).as("still running 10 s after the start").isFalse();
    }

    private String log() throws Exception {
        return Files.readString(dir.resolve("payment.log"));
    }
}
