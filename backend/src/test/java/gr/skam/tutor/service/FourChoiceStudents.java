package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import gr.skam.tutor.dto.EnrollmentInput;
import gr.skam.tutor.dto.StudentInput;
import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.Grade;
import gr.skam.tutor.entity.GroupPreference;

/**
 * Three students of one region for the standard week of {@link StudentFixtures}, each taking
 * one lesson alone (60 minutes) of a subject, with four one-hour choices:
 *
 * <pre>
 *          1st        2nd        3rd        4th
 * Άννα     Tue 16:00  Tue 19:00  Thu 17:00  Tue 20:00
 * Νίκος    Tue 17:00  Tue 20:00  Thu 18:00  Tue 19:00
 * Ελένη    Thu 19:00  Thu 17:00  Tue 16:00  Tue 17:00
 * </pre>
 *
 * <p>With three lessons all three must move in an alternative, so the best gives everyone
 * their first choice, and each alternative the next choice of everyone: 3, 6 and 9 steps
 * below the first. There is no fourth alternative.
 */
final class FourChoiceStudents {

    private FourChoiceStudents() {
        // Static helper only.
    }

    /**
     * Registers the three students.
     *
     * @return the ids of Άννα, Νίκος and Ελένη
     */
    static List<Long> register(StudentService students, Long teacherId, Long subjectId,
            Long regionId) {
        return List.of(
                students.register(teacherId, alone("Άννα", "anna", subjectId, regionId,
                        tue(16), tue(19), thu(17), tue(20))),
                students.register(teacherId, alone("Νίκος", "nikos", subjectId, regionId,
                        tue(17), tue(20), thu(18), tue(19))),
                students.register(teacherId, alone("Ελένη", "eleni", subjectId, regionId,
                        thu(19), thu(17), tue(16), tue(17))));
    }

    private static StudentInput alone(String name, String emailName, Long subjectId,
            Long regionId, WindowInput... choices) {
        return new StudentInput(name, emailName + "@example.gr", Grade.LYK_B, regionId,
                List.of(new EnrollmentInput(subjectId, 1, GroupPreference.ALONE)),
                List.of(choices), List.of());
    }

    private static WindowInput tue(int hour) {
        return oneHour(DayOfWeek.TUESDAY, hour);
    }

    private static WindowInput thu(int hour) {
        return oneHour(DayOfWeek.THURSDAY, hour);
    }

    private static WindowInput oneHour(DayOfWeek day, int hour) {
        return new WindowInput(day, LocalTime.of(hour, 0), LocalTime.of(hour + 1, 0));
    }
}
