package gr.skam.tutor.repository;

import java.time.DayOfWeek;
import java.util.List;

import gr.skam.tutor.entity.Enrollment;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;
import gr.skam.tutor.entity.Region;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.StudentContact;
import gr.skam.tutor.entity.Subject;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.entity.TimePreference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Saves students through the repository and reads them back from the database. Each test
 * clears the persistence context before reading, so the data really comes from SQL and not
 * from Hibernate's first-level cache.
 */
@DataJpaTest
class StudentRepositoryTest {

    private final StudentRepository students;
    private final RegionRepository regions;
    private final TestEntityManager entityManager;
    private final JdbcClient jdbc;

    private Teacher teacher;
    private Subject ancientGreek;
    private Region galatsi;

    StudentRepositoryTest(StudentRepository students, RegionRepository regions,
            TestEntityManager entityManager, JdbcClient jdbc) {
        this.students = students;
        this.regions = regions;
        this.entityManager = entityManager;
        this.jdbc = jdbc;
    }

    @BeforeEach
    void setUp() {
        teacher = entityManager.persist(Fixtures.teacher("maria@example.com"));
        ancientGreek = entityManager.persist(new Subject(teacher, "Αρχαία"));
        galatsi = regions.findByName("Γαλάτσι").orElseThrow();
    }

    private Student student(Teacher owner, String name, String email) {
        return new Student(owner, new StudentContact(name, email), Grade.LYK_C, galatsi,
                Fixtures.NOW);
    }

    private Long saveAndForget(Student student) {
        Long id = students.save(student).getId();
        entityManager.flush();
        entityManager.clear();
        return id;
    }

    @Test
    void savesStudentWithSubjectsAndPreferencesInOneSave() {
        Student nikos = student(teacher, "Νίκος Γεωργίου", "nikos@example.com");
        nikos.enrollIn(ancientGreek, 2, GroupPreference.EITHER);
        nikos.prefer(2, Fixtures.interval(DayOfWeek.THURSDAY, "16:00", "19:00"));
        nikos.prefer(1, Fixtures.interval(DayOfWeek.TUESDAY, "17:00", "20:00"));

        Long id = saveAndForget(nikos);
        Student loaded = students.findByIdAndTeacherId(id, teacher.getId()).orElseThrow();

        List<Enrollment> enrollments = loaded.getEnrollments();
        assertThat(enrollments).singleElement().satisfies(enrollment -> {
            assertThat(enrollment.getSubject().getName()).isEqualTo("Αρχαία");
            assertThat(enrollment.getLessonsPerWeek()).isEqualTo(2);
            assertThat(enrollment.getGroupPreference()).isEqualTo(GroupPreference.EITHER);
        });
        assertThat(loaded.getPreferences()).extracting(TimePreference::getPriority)
                .containsExactly(1, 2);
        assertThat(loaded.getPreferences().getFirst().getInterval())
                .isEqualTo(Fixtures.interval(DayOfWeek.TUESDAY, "17:00", "20:00"));
    }

    @Test
    void storesOnlyTheRegionOfTheStudent() {
        Long id = saveAndForget(student(teacher, "Νίκος Γεωργίου", "nikos@example.com"));

        Student loaded = students.findByIdAndTeacherId(id, teacher.getId()).orElseThrow();

        assertThat(loaded.getRegion().getName()).isEqualTo("Γαλάτσι");
        assertThat(loaded.getGrade().isExamYear()).isTrue();
    }

    @Test
    void anotherTeachersStudentIsNotFound() {
        Teacher other = entityManager.persist(Fixtures.teacher("other@example.com"));
        Long id = saveAndForget(student(teacher, "Νίκος Γεωργίου", "nikos@example.com"));

        assertThat(students.findByIdAndTeacherId(id, other.getId())).isEmpty();
    }

    @Test
    void listsOnlyTheTeachersOwnStudentsByName() {
        Teacher other = entityManager.persist(Fixtures.teacher("other@example.com"));
        saveAndForget(student(teacher, "Ζωή Κ.", "zoi@example.com"));
        saveAndForget(student(teacher, "Άννα Μ.", "anna@example.com"));
        saveAndForget(student(other, "Βασίλης Π.", "vasilis@example.com"));

        List<Student> listed = students.findByTeacherIdOrderByContactFullNameAsc(teacher.getId());

        assertThat(listed).extracting(s -> s.getContact().fullName())
                .containsExactly("Άννα Μ.", "Ζωή Κ.");
    }

    @Test
    void deletingStudentDeletesTheirSubjectsAndPreferences() {
        Student nikos = student(teacher, "Νίκος Γεωργίου", "nikos@example.com");
        nikos.enrollIn(ancientGreek, 1, GroupPreference.ALONE);
        nikos.prefer(1, Fixtures.interval(DayOfWeek.MONDAY, "17:00", "19:00"));
        Long id = saveAndForget(nikos);

        students.deleteById(id);
        entityManager.flush();

        assertThat(jdbc.sql("select count(*) from enrollment").query(Long.class).single())
                .isZero();
        assertThat(jdbc.sql("select count(*) from time_preference").query(Long.class).single())
                .isZero();
    }
}
