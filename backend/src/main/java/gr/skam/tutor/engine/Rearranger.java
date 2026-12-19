package gr.skam.tutor.engine;

/** Rearranges one week of the active timetable after cancellations. */
public interface Rearranger {

    /**
     * Rearranges the week.
     *
     * <p>Every lesson keeps its students, home and length; it stays at its time or moves to
     * another time of the same week inside the offered hours and one preference of each of
     * its students, starting on the hour or half hour, at or after the change's first free
     * slot, never at a time forbidden to one of them. A lesson made up goes to another day
     * than its own, and may also take the teacher's spare hours, where each student needs a
     * preference or a spare window of their own. Any other lesson moves only on its own day,
     * only if a lesson of that day is cancelled, and only to a time no student of it
     * likes less: the days a cancellation does not touch stay as they are. The rules of every
     * timetable hold: no overlap, time for the trips (the tutoring school included), one
     * lesson of a subject a day for a student. Lessons that started already stay.
     *
     * <p>The weights, strictly in this order: make up the lessons to be made up; the least
     * waiting between stops of a day; the fewest students whose lesson moves; the least
     * travel.
     *
     * @param change the week and its cancellations
     * @return the rearranged week; the same change always gives the same week
     * @throws NoScheduleFoundException if not even the week as it stands obeys the rules with
     *         today's data (since the timetable was built a trip grew longer, or the tutoring
     *         school took the time of a lesson), or the solver found no week within its
     *         work limit
     */
    Rearrangement rearrange(WeekChange change);
}
