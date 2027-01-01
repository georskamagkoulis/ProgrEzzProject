package gr.skam.tutor.service;

import java.util.Optional;

import gr.skam.tutor.entity.Emails;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Finds which teacher a Google account belongs to. */
@Component
class GoogleTeachers {

    private final TeacherRepository teachers;

    GoogleTeachers(TeacherRepository teachers) {
        this.teachers = teachers;
    }

    /**
     * Finds the teacher of an account. The first time by email, and from then on only by the
     * account's number: a new owner of the address, with another account, does not get in.
     *
     * @return the teacher's id; empty if there is no such teacher, Google does not answer for the
     *         email, or the teacher already signs in with another Google account
     */
    @Transactional
    Optional<Long> find(GoogleAccount account) {
        return teachers.findIdByGoogleSub(account.sub())
                .or(() -> account.ownEmail()
                        .map(Emails::normalize)
                        .flatMap(teachers::findIdByEmail)
                        // Before reading the teacher: two phones may sign in at once.
                        .flatMap(teachers::lockById)
                        // Links it the first time; another account is refused.
                        .filter(teacher -> teacher.linkGoogle(account.sub()))
                        .map(Teacher::getId));
    }
}
