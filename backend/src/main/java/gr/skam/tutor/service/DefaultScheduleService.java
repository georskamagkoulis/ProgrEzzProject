package gr.skam.tutor.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.dto.TimetableGap;
import gr.skam.tutor.dto.TimetableLesson;
import gr.skam.tutor.dto.TimetableSeat;
import gr.skam.tutor.engine.PlacedLesson;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.engine.Scheduler;
import gr.skam.tutor.engine.UnplacedLesson;
import org.springframework.stereotype.Service;

/**
 * Reads, solves and names, in that order.
 *
 * <p>Deliberately not {@code @Transactional}: the solver may run for many seconds, and a
 * transaction around it would hold a database connection all that time, so a few teachers
 * pressing the button at once could use up the pool. The reading has its own short
 * transaction in {@link ScheduleInputReader}, closed before the solver starts; the names come
 * from that same read, so they always match what the engine saw.
 */
@Service
class DefaultScheduleService implements ScheduleService {

    private final ScheduleInputReader reader;
    private final Scheduler scheduler;

    DefaultScheduleService(ScheduleInputReader reader, Scheduler scheduler) {
        this.reader = reader;
        this.scheduler = scheduler;
    }

    @Override
    public Timetable generate(Long teacherId) {
        ScheduleInput input = reader.read(teacherId);
        Schedule schedule = scheduler.schedule(input.problem());

        Names names = new Names(input.studentsById(), input.subjectNamesById());
        List<TimetableLesson> lessons = schedule.lessons().stream()
                .map(names::lesson)
                .toList();
        List<TimetableGap> gaps = schedule.unplaced().stream()
                .map(names::gap)
                .toList();
        return new Timetable(lessons, gaps, schedule.provenBest());
    }

    /** Puts names on the engine's ids; every id comes from the same snapshot as the names. */
    private record Names(Map<Long, StudentSummary> studentsById,
            Map<Long, String> subjectNamesById) {

        TimetableLesson lesson(PlacedLesson lesson) {
            StudentSummary host = student(lesson.hostLearnerId());
            List<TimetableSeat> seats = lesson.seats().stream()
                    .map(seat -> new TimetableSeat(seat.learnerId(),
                            student(seat.learnerId()).fullName(), seat.preferenceRank()))
                    .toList();
            return new TimetableLesson(lesson.time().day(), lesson.time().start(),
                    lesson.time().end(), subject(lesson.subjectId()), host.fullName(),
                    host.region(), seats);
        }

        TimetableGap gap(UnplacedLesson gap) {
            return new TimetableGap(gap.learnerId(), student(gap.learnerId()).fullName(),
                    subject(gap.subjectId()), gap.missing());
        }

        private StudentSummary student(long id) {
            return Optional.ofNullable(studentsById.get(id))
                    .orElseThrow(() -> new IllegalStateException("No name for student " + id));
        }

        private String subject(long id) {
            return Optional.ofNullable(subjectNamesById.get(id))
                    .orElseThrow(() -> new IllegalStateException("No name for subject " + id));
        }
    }
}
