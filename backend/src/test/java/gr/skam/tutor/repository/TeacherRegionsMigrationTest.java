package gr.skam.tutor.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** The teachers from before each had their own regions keep the whole list. */
class TeacherRegionsMigrationTest {

    // Its own database, alive until the JVM ends: nothing else may see it half migrated.
    private static final String URL = "jdbc:h2:mem:teacher-regions;DB_CLOSE_DELAY=-1";

    @Test
    void aTeacherFromBeforeWorksInEveryReadyRegion() {
        DriverManagerDataSource database = new DriverManagerDataSource(URL, "sa", "");
        JdbcClient jdbc = JdbcClient.create(database);
        Flyway.configure().dataSource(database).target("15").load().migrate();
        jdbc.sql("""
                insert into teacher (display_name, email, created_at)
                values ('Μαρία', 'maria@example.gr', timestamp '2026-09-07 08:00:00')
                """).update();

        Flyway.configure().dataSource(database).load().migrate();

        assertThat(jdbc.sql("""
                select count(*) from teacher_region tr join teacher t on t.id = tr.teacher_id
                where t.email = 'maria@example.gr'
                """).query(Integer.class).single()).isEqualTo(25);
    }
}
