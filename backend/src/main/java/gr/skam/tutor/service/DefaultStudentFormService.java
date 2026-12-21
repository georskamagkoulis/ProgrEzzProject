package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import gr.skam.tutor.dto.AnswerLink;
import gr.skam.tutor.dto.FormAnswer;
import gr.skam.tutor.dto.StudentAnswer;
import gr.skam.tutor.dto.StudentFormView;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.exception.ProblemCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultStudentFormService implements StudentFormService {

    private final OpenForms openForms;
    private final StudentFormReader reader;
    private final StudentRegistration registration;
    private final AnswerLinks links;
    private final Clock clock;

    DefaultStudentFormService(OpenForms openForms, StudentFormReader reader,
            StudentRegistration registration, AnswerLinks links, Clock clock) {
        this.openForms = openForms;
        this.reader = reader;
        this.registration = registration;
        this.links = links;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public StudentFormView form(String formToken) {
        return reader.read(openForms.teacherOf(formToken));
    }

    @Override
    public AnswerLink submit(String formToken, FormAnswer answer) {
        StudentInput input = Objects.requireNonNull(answer.student(), "student");
        Long teacherId = openForms.lockForAnswer(formToken);
        Student student = registration.register(teacherId, input, requireConfirmation(answer));
        student.confirm(Instant.now(clock));
        return links.giveTo(student);
    }

    @Override
    @Transactional(readOnly = true)
    public StudentAnswer answer(String answerToken) {
        AnswerLinks.Owner owner = links.find(answerToken);
        return new StudentAnswer(reader.read(owner.teacherId()),
                StudentInputs.of(owner.student()), owner.student().isConfirmed());
    }

    @Override
    public void change(String answerToken, FormAnswer answer) {
        StudentInput input = Objects.requireNonNull(answer.student(), "student");
        AnswerLinks.Owner owner = links.lockAndFind(answerToken);
        Student student = owner.student();
        if (student.isConfirmed()) {
            registration.change(owner.teacherId(), student, input, new Problems());
        } else {
            registration.change(owner.teacherId(), student, input, requireConfirmation(answer));
            student.confirm(Instant.now(clock));
        }
    }

    private static Problems requireConfirmation(FormAnswer answer) {
        Problems problems = new Problems();
        if (!Boolean.TRUE.equals(answer.confirmed())) {
            problems.add("confirmed", ProblemCode.REQUIRED);
        }
        return problems;
    }

    @Override
    public AnswerLink renewAnswerLink(Long teacherId, Long studentId) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(studentId, "studentId");
        return links.renew(teacherId, studentId);
    }
}
