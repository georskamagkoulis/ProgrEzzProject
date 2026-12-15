package gr.skam.tutor.entity;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Rules the entities enforce themselves, without a database. */
class EntityRulesTest {

    private static final Instant NOW = Instant.parse("2026-09-07T08:00:00Z");

    private final Teacher maria = new Teacher("Μαρία", "maria@example.com", NOW);
    private final Teacher eleni = new Teacher("Ελένη", "eleni@example.com", NOW);

    private Student studentOf(Teacher teacher) {
        return new Student(teacher, new StudentContact("Νίκος", "nikos@example.com"),
                Grade.LYK_B, new Region(), NOW);
    }

    @Test
    void studentCanTakeOwnTeachersSubject() {
        Student nikos = studentOf(maria);
        Subject ancientGreek = new Subject(maria, "Αρχαία");

        assertThatCode(() -> nikos.enrollIn(ancientGreek, 1, GroupPreference.ALONE))
                .doesNotThrowAnyException();
    }

    @Test
    void studentCannotTakeAnotherTeachersSubject() {
        Student nikos = studentOf(maria);
        Subject elenisSubject = new Subject(eleni, "Αρχαία");

        assertThatThrownBy(() -> nikos.enrollIn(elenisSubject, 1, GroupPreference.ALONE))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(nikos.getEnrollments()).isEmpty();
    }

    @Test
    void studentEmailIsStoredTrimmedAndInLowerCase() {
        StudentContact contact = new StudentContact("Νίκος", "  Nikos.G@Example.COM ");

        assertThat(contact.email()).isEqualTo("nikos.g@example.com");
    }

    @Test
    void teacherEmailIsStoredTrimmedAndInLowerCase() {
        Teacher teacher = new Teacher("Μαρία", " Maria@Example.com", NOW);

        assertThat(teacher.getEmail()).isEqualTo("maria@example.com");
    }

    @Test
    void travelTimeNeedsSavedRegions() {
        Region unsaved = new Region();

        assertThatThrownBy(() -> new TravelTime(maria, unsaved, unsaved, 10))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("saved");
    }

    @Test
    void onlyTheFinalYearIsTheExamYear() {
        assertThat(Grade.LYK_C.isExamYear()).isTrue();
        assertThat(Grade.LYK_B.isExamYear()).isFalse();
        assertThat(Grade.GYM_C.isExamYear()).isFalse();
    }
}
