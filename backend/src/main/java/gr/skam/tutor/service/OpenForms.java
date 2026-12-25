package gr.skam.tutor.service;

import gr.skam.tutor.exception.FormBusyException;
import gr.skam.tutor.exception.FormFullException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.repository.StudentFormRepository;
import gr.skam.tutor.repository.StudentRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Component;

/** Finds whose form a link opens, and whether it takes another student. Needs a transaction. */
@Component
class OpenForms {

    private final StudentFormRepository forms;
    private final TeacherRepository teachers;
    private final StudentRepository students;
    private final AnswerLimit limit;

    OpenForms(StudentFormRepository forms, TeacherRepository teachers,
            StudentRepository students, AnswerLimit limit) {
        this.forms = forms;
        this.teachers = teachers;
        this.students = students;
        this.limit = limit;
    }

    /**
     * The teacher of an open form.
     *
     * @throws ResourceNotFoundException if the link is unknown, replaced or closed
     */
    Long teacherOf(String token) {
        return forms.findTeacherOfOpenForm(token)
                .orElseThrow(() -> new ResourceNotFoundException("open form of this link"));
    }

    /**
     * The same, with the teacher's row locked, so that the form cannot close and no other
     * student can be added until the answer is saved.
     *
     * @throws ResourceNotFoundException if the link is unknown, replaced or closed
     * @throws FormFullException if the teacher already has as many students as allowed
     * @throws FormBusyException if the form took all its answers of the hour
     */
    Long lockForAnswer(String token) {
        Teachers.lock(teachers, teacherOf(token));
        // Again: the teacher may have closed the form while this waited for the lock.
        Long teacherId = teacherOf(token);
        StudentLimit.requireRoom(students, teacherId);
        limit.requireRoom(token, teacherId);
        return teacherId;
    }

    /** Counts an answer that was accepted, whether it added a student or not. */
    void answered(String token) {
        limit.count(token);
    }
}
