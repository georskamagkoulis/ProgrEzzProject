package gr.skam.tutor.web;

import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.util.Locale;

import com.jayway.jsonpath.JsonPath;
import gr.skam.tutor.dto.SetAsideLock;
import gr.skam.tutor.dto.SetAsideReason;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static gr.skam.tutor.web.TeacherApi.STUDENTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A student who changes subject and hours while the teacher already uses a timetable. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({LoginTestConfig.class, TimetableSteps.class})
class AnswerAfterTimetableTest {

    private static final String ANNA = "anna@example.gr";

    private static final String REGIONS = "/api/regions";
    private static final String NEW_REGION = "{\"name\": \"Σταυρός\"}";

    private final MockMvcTester mvc;
    private final LoginSteps logins;
    private final MovableClock clock;
    private final JdbcClient jdbc;
    private final TimetableSteps timetables;

    private TeacherApi maria;
    private FormApi forms;
    private Long teacherId;
    private String personal;
    private String firstAnswer;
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
        firstAnswer = onceAWeek(maria.addSubject("Μαθηματικά"));
        personal = forms.join(FormApi.open(maria), firstAnswer);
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

    private String annaPath() throws UnsupportedEncodingException {
        Integer anna = JsonPath.read(
                maria.get(STUDENTS).getResponse().getContentAsString(), "$[0].id");
        return STUDENTS + "/" + anna;
    }

    /** Moves Anna from the first region of the list to the second; gives both ids. */
    private int[] moveAnna() throws UnsupportedEncodingException {
        String regions = maria.get(REGIONS).getResponse().getContentAsString();
        int first = JsonPath.read(regions, "$[0].id");
        int other = JsonPath.read(regions, "$[1].id");
        assertThat(maria.put(annaPath(), firstAnswer
                .replace("\"regionId\": " + first, "\"regionId\": " + other)))
                .hasStatus(HttpStatus.NO_CONTENT);
        return new int[] {first, other};
    }

    /** Times the trip between the two regions moveAnna() gave. */
    private void timeTheTrip(int[] regions) {
        assertThat(maria.put("/api/travel-times", """
                {"travelTimes": [{"regionId": %d, "otherRegionId": %d, "minutes": 20}]}
                """.formatted(regions[0], regions[1]))).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void theSameAnswerFromTheTeacherIsNoChangeWhateverTheCaseOfTheEmail() throws Exception {
        timetables.use(teacherId);
        clock.advance(Duration.ofMinutes(1));

        assertThat(maria.put(annaPath(), firstAnswer.replace(ANNA, ANNA.toUpperCase(Locale.ROOT))))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertChangedSinceTimetable(false);
    }

    @Test
    void aTeacherWhoMovesTheStudentKeepsTheTimetableAndSetsTheLockAtTheOldHomeAside()
            throws Exception {
        timetables.use(teacherId);
        timetables.lockFirstLesson(teacherId);
        clock.advance(Duration.ofMinutes(1));

        moveAnna();

        // The build goes to the new home only: it needs no trip from the old one.
        assertChangedSinceTimetable(true);
        assertThat(timetables.active(teacherId).lessons()).hasSize(1);
        assertThat(timetables.build(teacherId).setAsideLocks()).extracting(SetAsideLock::reason)
                .containsExactly(SetAsideReason.NO_LONGER_FITS);
    }

    /**
     * The lessons of the timetable stay at the old home, the next build goes to the new one:
     * a week of this timetable waits for the trip between the two instead of failing, while
     * a new timetable does not need it.
     */
    @Test
    void afterAMoveOnlyAWeekOfTheTimetableNeedsTheTripFromTheOldRegion() throws Exception {
        timetables.use(teacherId);
        clock.advance(Duration.ofMinutes(1));

        int[] regions = moveAnna();

        assertThat(maria.get("/api/readiness")).bodyJson()
                .extractingPath("$.missingTravelTimes").asArray().isEmpty();
        assertThatThrownBy(() -> timetables.cancelFirstLesson(teacherId))
                .isInstanceOf(ScheduleNotReadyException.class);

        timeTheTrip(regions);
        assertThat(timetables.cancelFirstLesson(teacherId).makeUps()).hasSize(1);
    }

    /** A week of the timetable needs the trips there, and a lock is still listed by its region. */
    @Test
    void theRegionAStudentLeftStaysAsLongAsTheTimetableHasALessonThere() throws Exception {
        String regions = maria.get(REGIONS).getResponse().getContentAsString();
        String before = "\"regionId\": " + JsonPath.<Integer>read(regions, "$[0].id");
        int stavros = JsonPath.read(maria.post(REGIONS, NEW_REGION).getResponse()
                .getContentAsString(), "$.id");
        String atStavros = firstAnswer.replace(before, "\"regionId\": " + stavros);
        assertThat(maria.put(annaPath(), atStavros)).hasStatus(HttpStatus.NO_CONTENT);
        timetables.use(teacherId);
        timetables.lockFirstLesson(teacherId);
        assertThat(maria.put(annaPath(), firstAnswer)).hasStatus(HttpStatus.NO_CONTENT);

        MvcTestResult refused = maria.delete(REGIONS + "/" + stavros);
        assertThat(refused).hasStatus(HttpStatus.CONFLICT);
        assertThat(refused).bodyJson().extractingPath("$.timetable").isEqualTo(true);
        assertThat(refused).bodyJson().extractingPath("$.students").asArray().isEmpty();

        long old = timetables.active(teacherId).id();
        timetables.use(teacherId);
        assertThat(maria.delete(REGIONS + "/" + stavros)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(maria.get(REGIONS)).bodyText().doesNotContain("Σταυρός");
        assertThat(maria.get("/api/adjustments")).hasStatusOk().bodyText().contains("Σταυρός");
        // Added again, it is the same region as the one of the lock.
        assertThat(maria.post(REGIONS, NEW_REGION)).hasStatus(HttpStatus.CREATED)
                .bodyJson().extractingPath("$.id").isEqualTo(stavros);

        // The old timetable, chosen again, brings its region back: its weeks need the trips.
        assertThat(maria.delete(REGIONS + "/" + stavros)).hasStatus(HttpStatus.NO_CONTENT);
        for (int times = 0; times < 2; times++) {
            assertThat(maria.put("/api/timetables/active",
                    "{\"timetableId\": %d, \"rebuildAccepted\": true}".formatted(old)))
                    .hasStatus2xxSuccessful();
            assertThat(maria.get(REGIONS)).bodyText().containsOnlyOnce("Σταυρός");
        }
    }

    @Test
    void aRegionStaysAlsoForADraftAndForAnAlternativeOfTheLatestBuild() throws Exception {
        String regions = maria.get(REGIONS).getResponse().getContentAsString();
        int first = JsonPath.read(regions, "$[0].id");
        long draft = timetables.build(teacherId).best().id();
        moveAnna();
        assertThat(maria.delete(REGIONS + "/" + first)).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.timetable").isEqualTo(true);

        // Kept from the next build by being in use, then shown as an alternative of it.
        timetables.activate(teacherId, draft);
        long latest = timetables.build(teacherId).best().id();
        timetables.activate(teacherId, latest);
        jdbc.sql("update timetable set alternative_of = :latest where id = :draft")
                .param("latest", latest).param("draft", draft).update();
        assertThat(maria.delete(REGIONS + "/" + first)).hasStatus(HttpStatus.CONFLICT);
    }
}
