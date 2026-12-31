package gr.skam.tutor.engine;

import java.util.List;
import java.util.Optional;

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
     * <p>The problem's locked lessons take place exactly as locked, at the same host's home;
     * the others are arranged around them. Before the solver starts, the locks are tried newest
     * first; a lock that cannot be kept, with the data as it is now or together with the newer
     * locks kept, is set aside: listed in {@link Schedule#setAsideLocks()}, its students placed
     * like any others. No student has a lesson of a subject overlapping a time forbidden to
     * them for it; a lesson with no other time is left out.
     *
     * <p>The teacher's wishes ({@link ScheduleProblem#wishes()}) never raise the cost of what is
     * left out, but when not every lesson fits they may decide whose does not; and they may give
     * a student a later choice. {@link Score#brokenWishes()} counts those not kept.
     *
     * <p>When the students could have lessons in too many ways, only lessons on the hour are
     * tried, with those on the half hour that a preference or a lock needs; the timetable is
     * then never {@linkplain Schedule#provenBest() proven best}.
     *
     * @param problem the teacher's data
     * @return the timetable; the same problem always gives the same timetable
     * @throws NoScheduleFoundException if the solver found no timetable at all within its
     *         time limit, which only a very large problem can cause
     * @throws TooManyOptionsException if even the lessons on the hour are too many
     */
    Schedule schedule(ScheduleProblem problem);

    /**
     * Builds the best timetable that differs enough from every earlier one: an alternative
     * for the teacher to choose from.
     *
     * <p>Follows the rules of {@link #schedule}, and two more. It never places fewer lessons
     * than the first earlier timetable, counted on the problem as it is now: neither fewer in
     * all, nor fewer with exam-year lessons counted three times; so it can only be worse in
     * grouping, the teacher's wishes, preferred times and travel. And of every earlier
     * timetable, at least a quarter of the lessons, and at least three, move: a lesson
     * stays only if all its students again
     * have a lesson of that subject starting at the same day and time. Locked lessons
     * never move, so with many of them there may be no alternative. It searches with less
     * work than {@link #schedule}, and keeps and sets aside the same locks as it would. With
     * too many options it tries lessons on the hour, as {@link #schedule} does, and, if there is
     * room, at the times of the earlier timetables.
     *
     * @param problem the teacher's data, which may have changed since the earlier timetables
     *                were built (students who left are not compared)
     * @param earlier the timetables to differ from, the best one first; not empty
     * @return the alternative; empty if none differs enough without placing fewer lessons, or
     *         if the solver found none within its work limit
     * @throws IllegalArgumentException if {@code earlier} is empty
     * @throws TooManyOptionsException as for {@link #schedule}
     */
    Optional<Schedule> alternative(ScheduleProblem problem, List<Schedule> earlier);
}
