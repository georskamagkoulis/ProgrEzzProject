package gr.skam.tutor.service;

import java.util.Objects;

import gr.skam.tutor.dto.AnswerLink;
import gr.skam.tutor.dto.FormAnswer;
import gr.skam.tutor.dto.StudentAnswer;
import gr.skam.tutor.dto.StudentFormView;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultStudentFormService implements StudentFormService {

    private final OpenForms openForms;
    private final StudentFormReader reader;
    private final StudentRegistration registration;
    private final AnswerLinks links;
    private final PersonalLinkMail mail;

    DefaultStudentFormService(OpenForms openForms, StudentFormReader reader,
            StudentRegistration registration, AnswerLinks links, PersonalLinkMail mail) {
        this.openForms = openForms;
        this.reader = reader;
        this.registration = registration;
        this.links = links;
        this.mail = mail;
    }

    @Override
    @Transactional(readOnly = true)
    public StudentFormView form(String formToken) {
        return reader.read(openForms.teacherOf(formToken));
    }

    @Override
    public void submit(String formToken, FormAnswer answer) {
        StudentInput input = Objects.requireNonNull(answer.student(), "student");
        Long teacherId = openForms.lockForAnswer(formToken);
        StudentRegistration.FromForm result = registration.registerFromForm(teacherId, input,
                requireConfirmation(answer));
        openForms.answered(formToken);
        // Whoever sent it learns nothing about the difference: only the owner of the email does.
        if (result.isNew()) {
            mail.welcome(teacherId, result.student());
        } else {
            mail.alreadyAnswered(teacherId, result.student());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public StudentAnswer answer(String answerToken) {
        AnswerLinks.Owner owner = links.find(answerToken);
        Student student = owner.student();
        boolean mayBeAStranger = student.isEmailToConfirm();
        return new StudentAnswer(reader.read(owner.teacherId()),
                mayBeAStranger ? null : StudentInputs.of(student), student.isConfirmed(),
                mayBeAStranger);
    }

    @Override
    public void change(String answerToken, FormAnswer answer) {
        StudentInput input = Objects.requireNonNull(answer.student(), "student");
        AnswerLinks.Owner owner = links.lockAndFind(answerToken);
        Student student = owner.student();
        // Before any check of the data, whose problems would tell a stranger of the answer.
        // The page never gets here: it asks to confirm first.
        if (student.isEmailToConfirm()) {
            throw new ResourceNotFoundException("answer of a link not confirmed yet");
        }
        Long teacherId = owner.teacherId();
        Problems problems = student.isConfirmed() ? new Problems() : requireConfirmation(answer);
        registration.change(teacherId, student, input, problems);
    }

    @Override
    public void confirmEmail(String answerToken) {
        links.confirmEmail(answerToken);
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
        return mail.handOver(links.lockStudent(teacherId, studentId));
    }

    @Override
    public void emailAnswerLink(Long teacherId, Long studentId) {
        Objects.requireNonNull(teacherId, "teacherId");
        Objects.requireNonNull(studentId, "studentId");
        mail.askedByTheTeacher(teacherId, links.lockStudent(teacherId, studentId));
    }
}
