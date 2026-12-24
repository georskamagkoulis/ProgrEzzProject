package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.UnsentEmail;

/** Shows the teacher which emails have trouble leaving. */
public interface UnsentEmails {

    /**
     * Finds the emails to a teacher's students that did not leave at the first try, except
     * those about weeks that are over.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return those still being tried and those given up, oldest first; empty if all left
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    List<UnsentEmail> of(Long teacherId);
}
