package example.shop;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;

/** Reads what is in the current schema, through pg_catalog. */
public final class Schema {

    private Schema() {
    }

    public static List<String> tables(JdbcTemplate jdbc) {
        return jdbc.queryForList("""
                SELECT c.relname FROM pg_class c
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = current_schema() AND c.relkind IN ('r', 'p')
                ORDER BY c.relname
                """, String.class);
    }

    /** Applied scripts of one history table, as "version description". */
    public static List<String> history(JdbcTemplate jdbc, String historyTable) {
        return jdbc.queryForList("SELECT version || ' ' || description FROM " + historyTable
                + " WHERE success ORDER BY installed_rank", String.class);
    }
}
