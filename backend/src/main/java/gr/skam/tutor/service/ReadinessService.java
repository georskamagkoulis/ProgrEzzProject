package gr.skam.tutor.service;

import gr.skam.tutor.dto.ReadinessReport;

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
}
