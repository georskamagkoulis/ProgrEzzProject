package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.Duration;

import gr.skam.tutor.dto.SetAsideLock;
import gr.skam.tutor.dto.SetAsideReason;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.TimetableLesson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static gr.skam.tutor.web.TeacherApi.STUDENTS;
import static org.assertj.core.api.Assertions.assertThat;

/** A student who changes subject and hours while the teacher already uses a timetable. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({LoginTestConfig.class, TimetableSteps.class})
class AnswerAfterTimetableTest {

    private static final String ANNA = "anna@example.gr";

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final MovableClock clock;
    private final JdbcClient jdbc;
    private final TimetableSteps timetables;

    private TeacherApi maria;
    private FormApi forms;
    private Long teacherId;
    private String personal;
    private String otherAnswer;

    AnswerAfterTimetableTest(MockMvcTester mvc, LoginSteps logins, MovableClock clock,
            JdbcClient jdbc, TimetableSteps timetables) {
        this.mvc = mvc;
        this.logins = logins;
        this.clock = clock;
        this.jdbc = jdbc;
        this.timetables = timetables;
    }

    @BeforeEach
    void addOneStudent() throws Exception {
        // Also before: a teacher left by a failed cleanup would make the email a duplicate.
        deleteTeachers();
        logins.registerTeachers();
        maria = new TeacherApi(mvc, logins.signIn(LoginSteps.EMAIL));
        maria.saveWeek();
        assertThat(maria.put("/api/durations", """
                {"durations": [{"groupSize": 1, "minutes": 60}]}
                """)).hasStatus(HttpStatus.NO_CONTENT);
        teacherId = jdbc.sql("select id from teacher where email = :email")
                .param("email", LoginSteps.EMAIL).query(Long.class).single();
        forms = new FormApi(mvc, logins);
        String first = onceAWeek(maria.addSubject("Μαθηματικά"));
        personal = forms.join(FormApi.open(maria), first);
        otherAnswer = onceAWeek(maria.addSubject("Φυσική")).replace("17:00", "16:00")
                .replace("19:00", "17:00");
    }

    private String onceAWeek(long subjectId) throws UnsupportedEncodingException {
        return maria.student(ANNA, subjectId)
                .replace("\"lessonsPerWeek\": 2", "\"lessonsPerWeek\": 1");
    }

    @AfterEach
    void deleteTeachers() {
        logins.deleteTeachers();
    }

    private void assertChangedSinceTimetable(boolean expected) {
        assertThat(maria.get(STUDENTS)).bodyJson().extractingPath("$[0].changedSinceTimetable")
                .isEqualTo(expected);
    }

    @Test
    void theTeacherSeesTheChangeUntilANewTimetable() throws Exception {
        assertThat(forms.change(personal, otherAnswer)).hasStatus(HttpStatus.NO_CONTENT);
        assertChangedSinceTimetable(false);

        clock.advance(Duration.ofMinutes(1));
        timetables.use(teacherId);
        assertChangedSinceTimetable(false);
        assertThat(forms.change(personal, otherAnswer)).hasStatus(HttpStatus.NO_CONTENT);
        assertChangedSinceTimetable(false);

        clock.advance(Duration.ofMinutes(1));
        String renamed = otherAnswer.replace("Άννα", "Άννα Μαρία");
        assertThat(forms.change(personal, renamed)).hasStatus(HttpStatus.NO_CONTENT);
        assertChangedSinceTimetable(true);

        clock.advance(Duration.ofMinutes(1));
        timetables.use(teacherId);
        assertChangedSinceTimetable(false);
    }

    @Test
    void theTimetableStaysAndItsLessonsCanStillBeCancelled() {
        timetables.use(teacherId);

        assertThat(forms.change(personal, otherAnswer)).hasStatus(HttpStatus.NO_CONTENT);

        Timetable active = timetables.active(teacherId);
        assertThat(active.needsRebuild()).isFalse();
        assertThat(active.lessons()).extracting(TimetableLesson::subject)
                .containsExactly("Μαθηματικά");
        assertThat(timetables.cancelFirstLesson(teacherId).makeUps()).hasSize(1);
    }

    @Test
    void aLockOfASubjectTheStudentGaveUpIsSetAside() {
        timetables.use(teacherId);
        timetables.lockFirstLesson(teacherId);

        assertThat(forms.change(personal, otherAnswer)).hasStatus(HttpStatus.NO_CONTENT);

        TimetableChoices choices = timetables.build(teacherId);
        assertThat(choices.setAsideLocks()).extracting(SetAsideLock::reason)
                .containsExactly(SetAsideReason.NO_LONGER_FITS);
        assertThat(choices.best().lessons())
                .extracting(TimetableLesson::subject).containsExactly("Φυσική");
    }
}
