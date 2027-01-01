package gr.skam.tutor.dto;

import java.util.List;
import java.util.Objects;

/**
 * What the "make timetable" button gives: the best timetable and up to two alternatives, all
 * saved as drafts, and the locks they could not keep.
 *
 * @param best the best timetable found
 * @param alternatives up to two alternatives, each different enough from the best and from
 *                     each other, cheapest first (see {@link Trade}); fewer, or none, when no
 *                     such timetable places as many lessons as the best
 * @param setAsideLocks the teacher's locks that none of the timetables keeps, in week order;
 *                      every timetable of the build keeps all the others
 * @param adjustmentsChanged whether the teacher locked or forbade something, took it back, or
 *                           changed their wishes, since the build: that holds only in the next
 *                           build, and one more alternative of this one is refused. Erasing a
 *                           student or subject that a lock or forbidden time was about counts too
 */
public record TimetableChoices(Timetable best, List<Alternative> alternatives,
        List<SetAsideLock> setAsideLocks, boolean adjustmentsChanged) {

    /**
     * Keeps unmodifiable copies of the lists.
     *
     * @throws NullPointerException if a part is {@code null}
     */
    public TimetableChoices {
        Objects.requireNonNull(best, "best");
        alternatives = List.copyOf(alternatives);
        setAsideLocks = List.copyOf(setAsideLocks);
    }
}
