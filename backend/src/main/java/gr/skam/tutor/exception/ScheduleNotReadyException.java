package gr.skam.tutor.exception;

/**
 * Thrown when a timetable is requested before the teacher's data is complete: no week, no
 * lesson lengths, stale preferences or missing travel times.
 *
 * <p>Carries no details on purpose: the readiness report already lists them, and the app
 * shows it before offering the button. Will be mapped to HTTP 409.
 */
public class ScheduleNotReadyException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param teacherId the teacher, for the log
     */
    public ScheduleNotReadyException(Long teacherId) {
        super("Data of teacher " + teacherId + " is not ready for a timetable");
    }
}
