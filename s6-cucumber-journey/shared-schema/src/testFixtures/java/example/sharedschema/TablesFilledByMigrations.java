package example.sharedschema;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.jdbc.JdbcTestUtils;

/**
 * The tables of the current schema that hold rows right after the migrations ran, with their row counts: Flyway's
 * history tables, and tables a migration fills. The scenario cleanup keeps them and checks that their counts stay.
 */
public record TablesFilledByMigrations(Map<String, Integer> rowCounts) {

    static TablesFilledByMigrations readFrom(JdbcTemplate jdbc) {
        return new TablesFilledByMigrations(tablesOfCurrentSchema(jdbc).stream()
                .map(table -> Map.entry(table, JdbcTestUtils.countRowsInTable(jdbc, table)))
                .filter(table -> table.getValue() > 0)
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    public static List<String> tablesOfCurrentSchema(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname = current_schema() ORDER BY 1",
                String.class);
    }
}
