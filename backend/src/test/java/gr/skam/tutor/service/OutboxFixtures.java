package gr.skam.tutor.service;

import java.util.List;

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
        outbox.put(student, "Η ώρα σου", "Τρίτη 17:00");
    }

    void putAndCommit(Long studentId) {
        transaction.executeWithoutResult(status -> put(student(studentId)));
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
