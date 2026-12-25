package gr.skam.tutor.service;

import java.time.Instant;
import java.util.List;

import gr.skam.tutor.entity.EmailTopic;
import gr.skam.tutor.entity.OutgoingEmail;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.repository.OutgoingEmailRepository;
import gr.skam.tutor.repository.StudentRepository;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.transaction.support.TransactionTemplate;

/** Puts emails in the outbox in a transaction of their own, and shows what waits there. */
@TestComponent
class OutboxFixtures {

    private final Outbox outbox;
    private final OutgoingEmailRepository emails;
    private final StudentRepository students;
    private final TransactionTemplate transaction;

    OutboxFixtures(Outbox outbox, OutgoingEmailRepository emails, StudentRepository students,
            TransactionTemplate transaction) {
        this.outbox = outbox;
        this.emails = emails;
        this.students = students;
        this.transaction = transaction;
    }

    Student student(Long studentId) {
        return students.findById(studentId).orElseThrow();
    }

    /** Puts an email in the current transaction. */
    void put(Student student) {
        put(student, "Τρίτη 17:00");
    }

    private void put(Student student, String text) {
        outbox.put(student, EmailTopic.PERSONAL_LINK, "Η ώρα σου", text);
    }

    void putAndCommit(Long studentId) {
        transaction.executeWithoutResult(status -> put(student(studentId)));
    }

    void putAndCommit(Long studentId, String text) {
        transaction.executeWithoutResult(status -> put(student(studentId), text));
    }

    /** Puts an email that must not leave before this moment. */
    void putAndCommitUntil(Long studentId, Instant leavesAt) {
        transaction.executeWithoutResult(status -> outbox.put(student(studentId),
                EmailTopic.PERSONAL_LINK, "Το link σου", "Άνοιξέ το", leavesAt));
    }

    void putAndRollBack(Long studentId) {
        transaction.executeWithoutResult(status -> {
            put(student(studentId));
            status.setRollbackOnly();
        });
    }

    /** The emails of these students that have not left, given up ones included. */
    List<OutgoingEmail> waiting(List<Long> studentIds) {
        return emails.findAll().stream()
                .filter(email -> studentIds.contains(email.getStudentId()))
                .toList();
    }
}
