package gr.skam.tutor.service;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.StudentContact;

/** Turns stored students back into the form they were submitted in. */
final class StudentInputs {

    private StudentInputs() {
        // Static helper only.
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
