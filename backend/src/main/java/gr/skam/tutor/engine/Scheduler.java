package gr.skam.tutor.engine;

/**
 * Builds a weekly timetable from a teacher's data.
 *
 * <p>An interface so that the application depends on "build a timetable", not on OR-Tools.
 */
public interface Scheduler {

    /**
     * Builds the best timetable it can find.
     *
     * <p>Always returns a timetable, even when not every lesson fits: what does not fit is
     * listed in {@link Schedule#unplaced()}. Lessons are placed only inside the offered
     * hours and inside one preference of every student in them, starting on the hour or half
     * hour, with time for the teacher's trip between two lessons in a row; nobody is placed in a
     * group against their wish to be alone.
     *
     * @param problem the teacher's data
     * @return the timetable; the same problem always gives the same timetable
     * @throws NoScheduleFoundException if the solver found no timetable at all within its
     *         time limit, which only a very large problem can cause
     */
    Schedule schedule(ScheduleProblem problem);
}
