package gr.skam.tutor.repository;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Writes rows with plain SQL, bypassing Java, to prove that the database itself refuses bad
 * data: the last line of defence if a bug or a future client skips the Java checks.
 *
 * <p>Two rules keep these tests honest on both databases:
 * <ul>
 *   <li>Every rejected row differs in one value from a row that a sibling test shows is
 *       accepted, so a failure cannot come from a typo in the test's SQL.</li>
 *   <li>Each test expects at most one failing statement, as its last statement. Each test
 *       runs in one transaction, and after an error PostgreSQL rejects every further
 *       statement of that transaction ("current transaction is aborted"); H2 does not, so a
 *       second expected failure would pass locally and fail, or pass for the wrong reason,
 *       on PostgreSQL. Parameterized tests are fine: each case is its own transaction.</li>
 * </ul>
 */
@DataJpaTest
class SchemaConstraintsTest {

    private final JdbcClient jdbc;

    private long teacherId;
    private long galatsiId;
    private long heraklionId;

    SchemaConstraintsTest(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @BeforeEach
    void setUp() {
        teacherId = insertTeacher("maria@example.com");
        galatsiId = regionId("Γαλάτσι");
        heraklionId = regionId("Νέο Ηράκλειο");
    }

    private long insertTeacher(String email) {
        jdbc.sql("""
                insert into teacher (display_name, email, created_at)
                values ('Μαρία', :email, timestamp with time zone '2026-09-07 08:00:00+00')
                """).param("email", email).update();
        return jdbc.sql("select id from teacher where email = :email")
                .param("email", email).query(Long.class).single();
    }

    private long regionId(String name) {
        return jdbc.sql("select id from region where name = :name")
                .param("name", name).query(Long.class).single();
    }

    private long count(String table) {
        return jdbc.sql("select count(*) from " + table).query(Long.class).single();
    }

    private void insertWindow(String kind, int day, String start, String end) {
        jdbc.sql("""
                insert into teacher_time_window
                        (teacher_id, kind, day_of_week, start_time, end_time)
                values (:teacher, :kind, :day, cast(:start as time), cast(:end as time))
                """)
                .param("teacher", teacherId).param("kind", kind).param("day", day)
                .param("start", start).param("end", end)
                .update();
    }

    private void insertDuration(int groupSize, int minutes) {
        jdbc.sql("""
                insert into lesson_duration (teacher_id, group_size, minutes)
                values (:teacher, :size, :minutes)
                """).param("teacher", teacherId).param("size", groupSize)
                .param("minutes", minutes).update();
    }

    private void insertTravel(long from, long to, int minutes) {
        jdbc.sql("""
                insert into travel_time (teacher_id, from_region_id, to_region_id, minutes)
                values (:teacher, :from, :to, :minutes)
                """).param("teacher", teacherId).param("from", from).param("to", to)
                .param("minutes", minutes).update();
    }

    private long insertSubject(String name) {
        jdbc.sql("insert into subject (teacher_id, name) values (:teacher, :name)")
                .param("teacher", teacherId).param("name", name).update();
        return jdbc.sql("select id from subject where teacher_id = :teacher and name = :name")
                .param("teacher", teacherId).param("name", name).query(Long.class).single();
    }

    private long insertStudent(long teacher, String email, String grade, long region) {
        jdbc.sql("""
                insert into student (teacher_id, full_name, email, grade, region_id, created_at)
                values (:teacher, 'Νίκος', :email, :grade, :region,
                        timestamp with time zone '2026-09-07 08:00:00+00')
                """)
                .param("teacher", teacher).param("email", email).param("grade", grade)
                .param("region", region)
                .update();
        return jdbc.sql("select id from student where teacher_id = :teacher and email = :email")
                .param("teacher", teacher).param("email", email).query(Long.class).single();
    }

    private long insertStudent() {
        return insertStudent(teacherId, "nikos@example.com", "LYK_C", galatsiId);
    }

    private void insertEnrollment(long student, long subject, int lessons, String group) {
        jdbc.sql("""
                insert into enrollment (student_id, subject_id, lessons_per_week, group_preference)
                values (:student, :subject, :lessons, :group)
                """)
                .param("student", student).param("subject", subject)
                .param("lessons", lessons).param("group", group)
                .update();
    }

    private void insertPreference(long student, int priority, int day, String start,
            String end) {
        jdbc.sql("""
                insert into time_preference
                        (student_id, priority, day_of_week, start_time, end_time)
                values (:student, :priority, :day, cast(:start as time), cast(:end as time))
                """)
                .param("student", student).param("priority", priority).param("day", day)
                .param("start", start).param("end", end)
                .update();
    }

    private void insertPreference(long student, int priority) {
        insertPreference(student, priority, 2, "17:00", "20:00");
    }

    // ---- teacher ----

    @Test
    void rejectsSecondTeacherWithSameEmail() {
        assertThatThrownBy(() -> insertTeacher("maria@example.com"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /**
     * GDPR erasure: deleting a teacher removes everything they own, through every path
     * (teacher to student to enrollment, and teacher to subject to enrollment).
     *
     * <p>Counts are compared with a snapshot taken before this teacher's rows are added, not
     * with zero, so rows that another test class committed and failed to clean up cannot
     * make this test fail for a reason that is not its own.
     */
    @Test
    void deletingTeacherDeletesAllTheirData() {
        List<String> owned = List.of("student", "enrollment", "time_preference", "subject",
                "teacher_time_window", "lesson_duration", "travel_time");
        Map<String, Long> before = owned.stream()
                .collect(Collectors.toMap(table -> table, this::count));
        long subject = insertSubject("Αρχαία");
        long student = insertStudent();
        insertEnrollment(student, subject, 2, "EITHER");
        insertPreference(student, 1);
        insertWindow("WORK", 2, "17:00", "20:00");
        insertDuration(1, 60);
        insertTravel(Math.min(galatsiId, heraklionId), Math.max(galatsiId, heraklionId), 15);

        jdbc.sql("delete from teacher where id = :id").param("id", teacherId).update();

        assertThat(owned).allSatisfy(
                table -> assertThat(count(table)).as(table).isEqualTo(before.get(table)));
        assertThat(count("region")).isEqualTo(25);
    }

    // ---- teacher_time_window ----

    @Test
    void acceptsValidWindow() {
        assertThatCode(() -> insertWindow("WORK", 2, "17:00", "20:00"))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{4}")
    @CsvSource({
        "WORK,    2, 20:00, 17:00, ends before it starts",
        "WORK,    2, 17:00, 17:00, ends when it starts",
        "WORK,    2, 17:10, 20:00, starts off the quarter hour",
        "WORK,    2, 17:00, 19:50, ends off the quarter hour",
        "WORK,    2, 17:00:30, 20:00, has seconds",
        "WORK,    0, 17:00, 20:00, day 0 does not exist",
        "WORK,    8, 17:00, 20:00, day 8 does not exist",
        "HOLIDAY, 2, 17:00, 20:00, unknown kind"
    })
    void rejectsInvalidWindow(String kind, int day, String start, String end, String reason) {
        assertThatThrownBy(() -> insertWindow(kind, day, start, end))
                .as(reason)
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- lesson_duration ----

    @Test
    void acceptsValidDurations() {
        assertThatCode(() -> {
            insertDuration(1, 60);
            insertDuration(6, 240);
        }).doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{0} students, {1} minutes")
    @CsvSource({"0, 60", "7, 60", "1, 50", "1, 0", "1, 255"})
    void rejectsInvalidDuration(int groupSize, int minutes) {
        assertThatThrownBy(() -> insertDuration(groupSize, minutes))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsSecondDurationForSameGroupSize() {
        insertDuration(1, 60);

        assertThatThrownBy(() -> insertDuration(1, 45))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- travel_time ----

    @Test
    void acceptsTravelPairInStoredOrder() {
        long from = Math.min(galatsiId, heraklionId);
        long to = Math.max(galatsiId, heraklionId);

        assertThatCode(() -> insertTravel(from, to, 15)).doesNotThrowAnyException();
    }

    @Test
    void rejectsTravelPairInReverseOrder() {
        long from = Math.max(galatsiId, heraklionId);
        long to = Math.min(galatsiId, heraklionId);

        assertThatThrownBy(() -> insertTravel(from, to, 15))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsTravelInsideOneRegion() {
        assertThatThrownBy(() -> insertTravel(galatsiId, galatsiId, 15))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest(name = "{0} minutes")
    @ValueSource(ints = {0, 181})
    void rejectsTravelMinutesOutOfRange(int minutes) {
        long from = Math.min(galatsiId, heraklionId);
        long to = Math.max(galatsiId, heraklionId);

        assertThatThrownBy(() -> insertTravel(from, to, minutes))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- student ----

    @Test
    void acceptsValidStudent() {
        assertThatCode(this::insertStudent).doesNotThrowAnyException();
    }

    @Test
    void rejectsUnknownGrade() {
        assertThatThrownBy(() -> insertStudent(teacherId, "nikos@example.com", "UNI_A", galatsiId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsUnknownRegion() {
        assertThatThrownBy(() -> insertStudent(teacherId, "nikos@example.com", "LYK_C", -1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsSameStudentEmailTwiceForOneTeacher() {
        insertStudent();

        assertThatThrownBy(() -> insertStudent(teacherId, "nikos@example.com", "LYK_B", galatsiId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void allowsSameStudentEmailForTwoTeachers() {
        long otherTeacher = insertTeacher("other@example.com");
        insertStudent();

        assertThatCode(() -> insertStudent(otherTeacher, "nikos@example.com", "LYK_C", galatsiId))
                .doesNotThrowAnyException();
    }

    // ---- enrollment ----

    @Test
    void acceptsValidEnrollments() {
        long student = insertStudent();
        long ancient = insertSubject("Αρχαία");
        long essay = insertSubject("Έκθεση");

        assertThatCode(() -> {
            insertEnrollment(student, ancient, 1, "ALONE");
            insertEnrollment(student, essay, 5, "GROUP");
        }).doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{0} lessons, {1}")
    @CsvSource({"0, ALONE", "6, ALONE", "2, PAIR"})
    void rejectsInvalidEnrollment(int lessons, String group) {
        long student = insertStudent();
        long subject = insertSubject("Αρχαία");

        assertThatThrownBy(() -> insertEnrollment(student, subject, lessons, group))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsSameSubjectTwiceForOneStudent() {
        long student = insertStudent();
        long subject = insertSubject("Αρχαία");
        insertEnrollment(student, subject, 1, "ALONE");

        assertThatThrownBy(() -> insertEnrollment(student, subject, 2, "GROUP"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- time_preference ----

    @Test
    void acceptsPreferencesRankedOneToTen() {
        long student = insertStudent();

        assertThatCode(() -> {
            insertPreference(student, 1);
            insertPreference(student, 10);
        }).doesNotThrowAnyException();
    }

    @Test
    void rejectsTwoPreferencesWithTheSameRank() {
        long student = insertStudent();
        insertPreference(student, 1);

        assertThatThrownBy(() -> insertPreference(student, 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest(name = "rank {0}")
    @ValueSource(ints = {0, 11})
    void rejectsRankOutsideOneToTen(int priority) {
        long student = insertStudent();

        assertThatThrownBy(() -> insertPreference(student, priority))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest(name = "{3}")
    @CsvSource({
        "2, 20:00, 17:00, ends before it starts",
        "2, 17:10, 20:00, starts off the quarter hour",
        "2, 17:00, 19:50, ends off the quarter hour",
        "2, 17:00:30, 20:00, has seconds",
        "0, 17:00, 20:00, day 0 does not exist",
        "8, 17:00, 20:00, day 8 does not exist"
    })
    void rejectsInvalidPreferenceTime(int day, String start, String end, String reason) {
        long student = insertStudent();

        assertThatThrownBy(() -> insertPreference(student, 1, day, start, end))
                .as(reason)
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- windows for lessons made up ----

    private void insertMakeupWindow(long student, int day, String start, String end) {
        jdbc.sql("""
                insert into student_makeup_window
                        (student_id, day_of_week, start_time, end_time)
                values (:student, :day, cast(:start as time), cast(:end as time))
                """)
                .param("student", student).param("day", day)
                .param("start", start).param("end", end)
                .update();
    }

    @Test
    void acceptsMakeupWindowsAndDeletesThemWithTheStudent() {
        long student = insertStudent();
        long before = count("student_makeup_window");
        insertMakeupWindow(student, 7, "11:00", "12:30");
        insertMakeupWindow(student, 7, "18:00", "19:00");
        assertThat(count("student_makeup_window")).isEqualTo(before + 2);

        jdbc.sql("delete from student where id = :id").param("id", student).update();

        assertThat(count("student_makeup_window")).isEqualTo(before);
    }

    @ParameterizedTest(name = "{3}")
    @CsvSource({
        "7, 12:30, 11:00, ends before it starts",
        "7, 11:10, 12:30, starts off the quarter hour",
        "7, 11:00, 12:20, ends off the quarter hour",
        "8, 11:00, 12:30, day 8 does not exist"
    })
    void rejectsInvalidMakeupWindow(int day, String start, String end, String reason) {
        long student = insertStudent();

        assertThatThrownBy(() -> insertMakeupWindow(student, day, start, end))
                .as(reason)
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- GDPR ----

    /**
     * GDPR guard: the student table holds exactly these columns. Adding one, such as an
     * address, fails this test on purpose, so it cannot happen without a conscious decision
     * (and an update here, reviewed with the privacy rules in CLAUDE.md).
     */
    @Test
    void studentTableHoldsOnlyTheAgreedPersonalData() {
        List<String> columns = jdbc.sql("""
                select column_name from information_schema.columns
                where table_name = 'student' and table_schema = 'public'
                """).query(String.class).list();

        assertThat(columns).containsExactlyInAnyOrder(
                "id", "teacher_id", "full_name", "email", "grade", "region_id", "created_at",
                // The student form: a hash, a date and a count, no new fact about the person.
                "answer_token_hash", "confirmed_at", "answer_version", "email_confirmed_at",
                        "answer_link_mailed");
    }
}
