package example.sharedschema.cucumber;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import example.sharedschema.TablesFilledByMigrations;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import org.awaitility.Awaitility;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.core.EventPublicationRegistry;
import org.springframework.modulith.events.core.TargetEventPublication;
import org.springframework.test.jdbc.JdbcTestUtils;

/**
 * Cucumber hooks for every run that adds this package to its glue.
 * Before a scenario: waits until every event publication is complete, then empties every table of the current schema
 * except those the migrations filled. After a scenario: waits again, so a scenario that leaves a publication open
 * fails itself, the last one included, then checks that the tables the migrations filled kept their row counts.
 * A wait that times out names the open publications.
 */
public class ScenarioCleanup {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EventPublicationRegistry registry;

    @Autowired
    TablesFilledByMigrations filledByMigrations;

    @Value("${scenario-cleanup.timeout:10s}")
    Duration timeout;

    @Before
    public void completePublicationsThenEmptyTables() {
        awaitCompletePublications("before the scenario");
        var tables = TablesFilledByMigrations.tablesOfCurrentSchema(jdbc).stream()
                .filter(table -> !filledByMigrations.rowCounts().containsKey(table))
                .toList();
        jdbc.execute("TRUNCATE TABLE " + String.join(", ", tables));
    }

    @After
    public void completePublicationsAndKeepFilledTables() {
        awaitCompletePublications("after the scenario");
        filledByMigrations.rowCounts().forEach((table, rows) -> assertThat(JdbcTestUtils.countRowsInTable(jdbc, table))
                .as("rows in %s, a table the migrations filled", table)
                .isEqualTo(rows));
    }

    private void awaitCompletePublications(String when) {
        Awaitility.await().atMost(timeout).untilAsserted(() ->
                assertThat(registry.findIncompletePublications()).map(ScenarioCleanup::describe)
                        .as("open event publications " + when)
                        .isEmpty());
    }

    private static String describe(TargetEventPublication publication) {
        return publication.getEvent() + " -> " + publication.getTargetIdentifier().getValue()
                + " (" + publication.getStatus() + ")";
    }
}
