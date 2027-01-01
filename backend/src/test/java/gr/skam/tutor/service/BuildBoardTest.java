package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.BuildStatus.Failure;
import gr.skam.tutor.dto.BuildStatus.Kind;
import gr.skam.tutor.dto.BuildStatus.State;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableChoices;
import gr.skam.tutor.dto.WishesNotKept;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** One piece of work per teacher, and work that ends late never writes over a newer one. */
class BuildBoardTest {

    private static final Long MARIA = 1L;
    private static final Long NIKOS = 2L;
    private static final TimetableChoices BEST_ONLY = new TimetableChoices(
            new Timetable(7, List.of(), List.of(), true, false, List.of(),
            WishesNotKept.NONE), List.of(), List.of(),
            false);

    private final BuildBoard board = new BuildBoard();

    @Test
    void aSecondPressWhileTheFirstIsUnderWayQueuesNothing() {
        long first = board.queue(MARIA, Kind.BUILD).orElseThrow();

        assertThat(board.queue(MARIA, Kind.ANOTHER)).isEmpty();
        board.update(MARIA, first, BuildProgress::running);
        assertThat(board.queue(MARIA, Kind.BUILD)).isEmpty();
        assertThat(board.latest(MARIA)).map(BuildProgress::state).contains(State.RUNNING);
    }

    @Test
    void eachTeacherHasTheirOwnWork() {
        board.queue(MARIA, Kind.BUILD);

        assertThat(board.queue(NIKOS, Kind.BUILD)).isPresent();
        assertThat(board.latest(3L)).isEmpty();
    }

    @Test
    void endedWorkNoLongerChangesAndOneMoreKeepsTheBuildBeforeIt() {
        long first = board.queue(MARIA, Kind.BUILD).orElseThrow();
        board.update(MARIA, first, progress -> progress.saved(BEST_ONLY));
        board.update(MARIA, first, progress -> progress.done(false));
        board.update(MARIA, first, progress -> progress.failed(Failure.SERVER_ERROR));
        assertThat(board.latest(MARIA)).map(BuildProgress::state).contains(State.DONE);

        long second = board.queue(MARIA, Kind.ANOTHER).orElseThrow();
        board.update(MARIA, first, BuildProgress::running);

        assertThat(second).isNotEqualTo(first);
        assertThat(board.latest(MARIA)).contains(new BuildProgress(Kind.ANOTHER, State.QUEUED,
                null, 7L, List.of(), false));
    }

    @Test
    void aFailureKeepsTheBestAlreadySavedAndEndsTheWorkOnce() {
        long work = board.queue(MARIA, Kind.BUILD).orElseThrow();
        board.update(MARIA, work, progress -> progress.saved(BEST_ONLY));

        board.update(MARIA, work, progress -> progress.failed(Failure.CHANGED_MEANWHILE));
        board.update(MARIA, work, progress -> progress.failed(Failure.SERVER_ERROR));

        assertThat(board.latest(MARIA)).contains(new BuildProgress(Kind.BUILD, State.FAILED,
                Failure.CHANGED_MEANWHILE, 7L, List.of(), false));
    }
}
