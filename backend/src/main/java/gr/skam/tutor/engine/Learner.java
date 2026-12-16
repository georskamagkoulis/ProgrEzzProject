package gr.skam.tutor.engine;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * A student as the engine sees it: no name or email, only what the timetable depends on.
 *
 * @param id the student's id, used to report where each student was placed
 * @param cohort the student's grade; students share a group lesson only with students of the
 *               same cohort and subject, because each grade has its own syllabus
 * @param examYear whether the student is in the last year of upper high school (Γ΄ Λυκείου),
 *                 whose preferences weigh more (the third weight)
 * @param regionId where the student lives; a lesson takes place at a member's home
 * @param courses the subjects the student takes, at most one entry per subject
 * @param preferences the windows the student can make, first choice first; a lesson is
 *                    placed only inside one of them
 */
public record Learner(long id, String cohort, boolean examYear, long regionId,
        List<Course> courses, List<WeekWindow> preferences) {

    /**
     * Checks the student as they are created and keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if {@code cohort}, a list, or an element of one is
     *         {@code null}
     * @throws IllegalArgumentException if a subject appears in two courses
     */
    public Learner {
        Objects.requireNonNull(cohort, "cohort");
        courses = List.copyOf(courses);
        preferences = List.copyOf(preferences);
        Set<Long> subjects = new HashSet<>();
        for (Course course : courses) {
            if (!subjects.add(course.subjectId())) {
                throw new IllegalArgumentException("subject " + course.subjectId()
                        + " appears twice for student " + id);
            }
        }
    }

    /** Returns the student's course in a subject, or empty if they do not take it. */
    Optional<Course> course(long subjectId) {
        return courses.stream()
                .filter(course -> course.subjectId() == subjectId)
                .findFirst();
    }

    /**
     * Returns the rank of the best preference that holds the whole of {@code [startSlot,
     * endSlot)}: 1 for the first choice, 2 for the second, and so on (the second weight).
     *
     * <p>One preference must hold the whole lesson. Two touching preferences, say 17:00-18:00
     * and 18:00-19:00, do not combine into one for a 17:30-18:30 lesson: such a lesson would
     * have no single rank, and the student said two separate windows, not one long one.
     *
     * @return the best rank, or empty if no preference holds the lesson
     */
    OptionalInt rankOf(int startSlot, int endSlot) {
        for (int i = 0; i < preferences.size(); i++) {
            WeekWindow window = preferences.get(i);
            if (window.startSlot() <= startSlot && endSlot <= window.endSlot()) {
                return OptionalInt.of(i + 1);
            }
        }
        return OptionalInt.empty();
    }

    /** Tells whether the student may share a lesson of the subject with others. */
    boolean acceptsGroupIn(long subjectId) {
        return course(subjectId)
                .map(course -> course.grouping() != GroupChoice.ALONE)
                .orElse(false);
    }
}
