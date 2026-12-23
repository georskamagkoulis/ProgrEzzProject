package gr.skam.tutor.service;

import java.util.Set;

import gr.skam.tutor.dto.ReadinessReport;
import gr.skam.tutor.exception.ResourceNotFoundException;

/**
 * Answers "is the data ready for the engine?" before the teacher presses the button.
 *
 * <p>Changing the week or the lesson lengths never deletes students' preferences; this report
 * is where the teacher finds the ones that stopped fitting.
 */
public interface ReadinessService {

    /**
     * Checks the teacher's data for gaps and stale preferences.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the report; for an unknown teacher, everything is reported missing
     * @throws NullPointerException if {@code teacherId} is {@code null}
     */
    ReadinessReport check(Long teacherId);

    /**
     * The same check, counting only some of the students, as if the teacher had no others: what
     * a week of an existing timetable needs. A new student with gaps in their data does not
     * appear in it. The trips also count the regions where the active timetable's lessons take
     * place, which stay as they were built even after the teacher moves a student.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @param studentIds the students that count; ids that are not the teacher's are ignored
     * @return the report
     * @throws NullPointerException if an argument is {@code null}
     */
    ReadinessReport check(Long teacherId, Set<Long> studentIds);

    /**
     * What rearranging a week of the active timetable needs: the check above, for its students.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the report
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ResourceNotFoundException if the teacher is unknown or has no active timetable
     */
    ReadinessReport checkActiveTimetable(Long teacherId);
}
