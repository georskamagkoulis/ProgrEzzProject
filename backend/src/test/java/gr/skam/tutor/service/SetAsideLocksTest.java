package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.LockedLessonView;
import gr.skam.tutor.dto.SetAsideLock;
import gr.skam.tutor.dto.SetAsideReason;
import gr.skam.tutor.engine.LessonLock;
import gr.skam.tutor.engine.LockConflict;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Seat;
import gr.skam.tutor.engine.WeekWindow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Names on the locks the engine set aside, for a lock 7 kept and a lock 8 set aside. */
class SetAsideLocksTest {

    private static final LocalTime FOUR = LocalTime.of(16, 0);
    private static final LocalTime FIVE = LocalTime.of(17, 0);
    private static final LessonLock KEPT = lock(7L);
    private static final LessonLock SET_ASIDE = lock(8L);
    private static final LockedLessonView VIEW = new LockedLessonView(8L, DayOfWeek.TUESDAY,
            FOUR, FIVE, "Αρχαία", "Άννα", "Γαλάτσι", List.of("Άννα"));

    private static LessonLock lock(long id) {
        return new LessonLock(id, new PlacedLesson(10L, new WeekWindow(DayOfWeek.TUESDAY, FOUR,
                FIVE), 1L, 1L, List.of(new Seat(1L, 1))));
    }

    /** The app's codes are their own contract, but every kind has the code of its name. */
    @ParameterizedTest
    @EnumSource(LockConflict.Kind.class)
    void everyKindHasTheReasonOfTheSameName(LockConflict.Kind kind) {
        List<SetAsideLock> shown = SetAsideLocks.of(
                List.of(new LockConflict(kind, SET_ASIDE, Optional.empty())), List.of(VIEW));

        assertThat(shown).extracting(SetAsideLock::reason)
                .containsExactly(SetAsideReason.valueOf(kind.name()));
    }

    @Test
    void theNewerLockKeptIsNamedByItsId() {
        List<SetAsideLock> shown = SetAsideLocks.of(List.of(new LockConflict(
                LockConflict.Kind.OVERLAP, SET_ASIDE, Optional.of(KEPT))), List.of(VIEW));

        assertThat(shown).containsExactly(
                new SetAsideLock(VIEW, SetAsideReason.OVERLAP, List.of(7L)));
    }

    /** The locks and the problem are read in one snapshot, so a missing lock is a bug. */
    @Test
    void aLockMissingFromTheSnapshotIsABug() {
        List<LockConflict> conflicts = List.of(new LockConflict(
                LockConflict.Kind.NO_LONGER_FITS, KEPT, Optional.empty()));
        List<LockedLessonView> views = List.of(VIEW);

        assertThatThrownBy(() -> SetAsideLocks.of(conflicts, views))
                .isInstanceOf(IllegalStateException.class);
    }
}
