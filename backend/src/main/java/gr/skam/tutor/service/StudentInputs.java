package gr.skam.tutor.service;

import java.util.Comparator;
import java.util.List;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.Emails;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.StudentContact;

/** Turns stored students back into the form they were submitted in. */
final class StudentInputs {

    private StudentInputs() {
        // Static helper only.
    }

    /**
     * Tells whether an answer is what is stored already, as the database keeps it: the email
     * in lower case, and the subjects and make-up hours in any order, since they have no rank.
     */
    static boolean isStored(Student student, StudentInput input) {
        String email = input.email() == null ? null : Emails.normalize(input.email());
        List<WindowInput> makeup = input.makeup().stream()
                .sorted(Comparator.comparing(WindowInput::day).thenComparing(WindowInput::start))
                .toList();
        StudentInput stored = of(student);
        return withSortedEnrollments(stored).equals(withSortedEnrollments(new StudentInput(
                input.fullName(), email, input.grade(), input.regionId(), input.enrollments(),
                input.preferences(), makeup)));
    }

    /** Subjects have no rank: taking them in another order is the same answer. */
    private static StudentInput withSortedEnrollments(StudentInput input) {
        List<EnrollmentInput> enrollments = input.enrollments().stream()
                .sorted(Comparator.comparing(EnrollmentInput::subjectId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        return new StudentInput(input.fullName(), input.email(), input.grade(),
                input.regionId(), enrollments, input.preferences(), input.makeup());
    }

    /** Reads lazy lists: call it inside the transaction that loaded the student. */
    static StudentInput of(Student student) {
        StudentContact contact = student.getContact();
        return new StudentInput(contact.fullName(), contact.email(), student.getGrade(),
                student.getRegionId(),
                student.getEnrollments().stream()
                        .map(taken -> new EnrollmentInput(taken.getSubjectId(),
                                taken.getLessonsPerWeek(), taken.getGroupPreference()))
                        .toList(),
                student.getPreferences().stream()
                        .map(preference -> WindowInput.of(preference.getInterval()))
                        .toList(),
                student.getMakeupWindows().stream().map(WindowInput::of).toList());
    }
}
