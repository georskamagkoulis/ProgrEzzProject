package gr.skam.tutor.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** A code sent just before the update belongs to no request, so it goes. */
class LoginRequestsMigrationTest {

    // Its own database, alive until the JVM ends: nothing else may see it half migrated.
    private static final String URL = "jdbc:h2:mem:login-requests;DB_CLOSE_DELAY=-1";

    @Test
    void theCodesFromBeforeDoNotStopTheUpdate() {
        DriverManagerDataSource database = new DriverManagerDataSource(URL, "sa", "");
        JdbcClient jdbc = JdbcClient.create(database);
        Flyway.configure().dataSource(database).target("17").load().migrate();
        jdbc.sql("""
                insert into teacher (display_name, email, created_at)
                values ('Μαρία', 'maria@example.gr', timestamp '2026-09-07 08:00:00')
                """).update();
        jdbc.sql("""
                insert into login_code
                    (teacher_id, code_hash, created_at, expires_at, attempts_left)
                select id, 'hash', timestamp '2026-09-07 08:00:00',
                    timestamp '2026-09-07 08:10:00', 5 from teacher
                """).update();

        Flyway.configure().dataSource(database).load().migrate();

        assertThat(jdbc.sql("select count(*) from login_code").query(Integer.class).single())
                .isZero();
    }
}
