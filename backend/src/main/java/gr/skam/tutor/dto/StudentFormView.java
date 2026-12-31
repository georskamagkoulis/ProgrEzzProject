package gr.skam.tutor.dto;

import java.util.List;

/**
 * What the student form shows: the teacher's name and the choices. Nothing about other
 * students.
 *
 * @param teacherName the name students know the teacher by
 * @param hours the hours offered for lessons, Monday first
 * @param makeupHours spare hours, only for lessons made up after a cancellation
 * @param subjects the subjects to choose from
 * @param regions the regions the teacher works in, to choose from
 * @param shortestLessonMinutes the least time a chosen window must give; {@code null} while the
 *                              teacher has not set lesson lengths
 */
public record StudentFormView(String teacherName, List<WindowInput> hours,
        List<WindowInput> makeupHours, List<SubjectOption> subjects,
        List<RegionOption> regions, Integer shortestLessonMinutes) {

    /** Copies the lists. */
    public StudentFormView {
        hours = List.copyOf(hours);
        makeupHours = List.copyOf(makeupHours);
        subjects = List.copyOf(subjects);
        regions = List.copyOf(regions);
    }
}
