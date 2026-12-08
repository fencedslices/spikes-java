package example.sharedschema;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.jdbc.JdbcTestUtils;

/**
 * The tables of the current schema that hold rows right after the migrations ran: Flyway's history tables, and
 * tables a migration fills. The scenario cleanup keeps them.
 */
public record TablesFilledByMigrations(Set<String> names) {

    static TablesFilledByMigrations readFrom(JdbcTemplate jdbc) {
        return new TablesFilledByMigrations(tablesOfCurrentSchema(jdbc).stream()
                .filter(table -> JdbcTestUtils.countRowsInTable(jdbc, table) > 0)
                .collect(Collectors.toUnmodifiableSet()));
    }

    public static List<String> tablesOfCurrentSchema(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname = current_schema() ORDER BY 1",
                String.class);
    }
}
