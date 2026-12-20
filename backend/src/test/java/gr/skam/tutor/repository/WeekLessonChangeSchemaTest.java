package gr.skam.tutor.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The rules of V9: what the database accepts as a change of one lesson in one week. */
@DataJpaTest
class WeekLessonChangeSchemaTest {

    private final JdbcClient jdbc;

    WeekLessonChangeSchemaTest(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** One teacher, student, subject, timetable and lesson, found again by their only names. */
    @BeforeEach
    void insertALesson() {
        jdbc.sql("""
                insert into teacher (display_name, email, created_at)
                values ('Week Change', 'week-change@example.gr', current_timestamp)
                """).update();
        jdbc.sql("""
                insert into subject (teacher_id, name)
                select id, 'Week change' from teacher where email = 'week-change@example.gr'
                """).update();
        jdbc.sql("""
                insert into student (teacher_id, full_name, email, grade, region_id, created_at)
                select t.id, 'Student', 'week-change-student@example.gr', 'LYK_B',
                        (select min(id) from region), current_timestamp
                from teacher t where t.email = 'week-change@example.gr'
                """).update();
        jdbc.sql("""
                insert into timetable (teacher_id, created_at, proven_best, placement_cost,
                        grouping_cost, preference_cost, travel_minutes, lesson_count,
                        adjustments_version)
                select id, current_timestamp, true, 0, 0, 0, 0, 1, 0
                from teacher where email = 'week-change@example.gr'
                """).update();
        jdbc.sql("""
                insert into timetable_lesson (timetable_id, subject_id, day_of_week, start_time,
                        end_time, host_student_id, region_id, seat_count)
                select tt.id, s.id, 2, time '16:00', time '17:00', st.id, st.region_id, 1
                from teacher t
                join timetable tt on tt.teacher_id = t.id
                join subject s on s.teacher_id = t.id
                join student st on st.teacher_id = t.id
                where t.email = 'week-change@example.gr'
                """).update();
    }

    private void insertChange(int cancellations, Integer day, String start, String end) {
        jdbc.sql("""
                insert into week_lesson_change (timetable_lesson_id, week_start, cancellations,
                        day_of_week, start_time, end_time)
                select l.id, date '2026-09-07', :cancellations, cast(:day as integer),
                        cast(:start as time), cast(:end as time)
                from timetable_lesson l join subject s on s.id = l.subject_id
                where s.name = 'Week change'
                """)
                .param("cancellations", cancellations).param("day", day)
                .param("start", start).param("end", end)
                .update();
    }

    private long changes() {
        return jdbc.sql("select count(*) from week_lesson_change").query(Long.class).single();
    }

    @ParameterizedTest(name = "{4}")
    @CsvSource({
        "1, , , , cancelled and not held",
        "1, 4, 17:00, 18:00, made up",
        "0, 2, 17:00, 18:00, moved"
    })
    void acceptsAChangeAndDeletesItWithTheLesson(int cancellations, Integer day, String start,
            String end, String reason) {
        insertChange(cancellations, day, start, end);
        assertThat(changes()).as(reason).isOne();

        jdbc.sql("delete from student where email = 'week-change-student@example.gr'").update();

        assertThat(changes()).as(reason).isZero();
    }

    @ParameterizedTest(name = "{4}")
    @CsvSource({
        "0, , , , not held though never cancelled",
        "3, 4, 17:00, 18:00, cancelled three times",
        "1, 4, , , a day without a time",
        "1, 4, 18:00, 17:00, ends before it starts",
        "1, 8, 17:00, 18:00, day 8 does not exist"
    })
    void rejectsAnInvalidChange(int cancellations, Integer day, String start, String end,
            String reason) {
        assertThatThrownBy(() -> insertChange(cancellations, day, start, end))
                .as(reason)
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsASecondChangeOfTheSameLessonAndWeek() {
        insertChange(1, null, null, null);

        assertThatThrownBy(() -> insertChange(0, 2, "17:00", "18:00"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
