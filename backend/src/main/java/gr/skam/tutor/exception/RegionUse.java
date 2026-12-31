package gr.skam.tutor.exception;

import java.util.List;

/**
 * What still needs a region that a teacher wants to remove.
 *
 * @param students the names of the students who live there, in Greek alphabetical order
 * @param school whether the tutoring school is there
 * @param timetable whether a saved timetable has a lesson there, such as of a student who moved
 *                  since
 * @param openForm whether it is the last region, and students can still fill in the form
 */
public record RegionUse(List<String> students, boolean school, boolean timetable,
        boolean openForm) {

    /** Copies the list. */
    public RegionUse {
        students = List.copyOf(students);
    }

    /**
     * Tells whether anything needs the region.
     *
     * @return {@code true} if it cannot be removed now
     */
    public boolean isNeeded() {
        return !students.isEmpty() || school || timetable || openForm;
    }
}
