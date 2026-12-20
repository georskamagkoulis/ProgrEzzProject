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
        Problems problems = new Problems();
        if (!Boolean.TRUE.equals(answer.confirmed())) {
            problems.add("confirmed", ProblemCode.REQUIRED);
        }
        Student student = registration.register(teacherId, input, problems);
        student.confirm(Instant.now(clock));
        return links.giveTo(student);
    }

    @Override
    @Transactional(readOnly = true)
    public StudentAnswer answer(String answerToken) {
        AnswerLinks.Owner owner = links.find(answerToken);
        return new StudentAnswer(reader.read(owner.teacherId()),
                StudentInputs.of(owner.student()));
    }

    @Override
    public void change(String answerToken, StudentInput input) {
        Objects.requireNonNull(input, "input");
        AnswerLinks.Owner owner = links.lockAndFind(answerToken);
        registration.change(owner.teacherId(), owner.student(), input);
    }

    @Override
    public AnswerLink renewAnswerLink(Long teacherId, Long studentId) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(studentId, "studentId");
        return links.renew(teacherId, studentId);
    }
}
