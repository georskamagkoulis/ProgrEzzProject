package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.Timetable;
import gr.skam.tutor.engine.Schedule;
import gr.skam.tutor.engine.Scheduler;
import org.springframework.stereotype.Service;

/**
 * Reads, solves, then saves and reads back, in that order.
 *
 * <p>Deliberately not {@code @Transactional}: the solver may run for many seconds, and a
 * transaction around it would hold a database connection all that time, so a few teachers
 * pressing the button at once could use up the pool. Reading ({@link ScheduleInputReader})
 * and saving with reading back ({@link TimetableDrafts}) are two short transactions of their
 * own beans.
 */
@Service
class DefaultScheduleService implements ScheduleService {

    private final ScheduleInputReader reader;
    private final Scheduler scheduler;
    private final TimetableDrafts drafts;

    DefaultScheduleService(ScheduleInputReader reader, Scheduler scheduler,
            TimetableDrafts drafts) {
        this.reader = reader;
        this.scheduler = scheduler;
        this.drafts = drafts;
    }

    @Override
    public Timetable generate(Long teacherId) {
        Schedule schedule = scheduler.schedule(reader.read(teacherId));
        return drafts.replaceDrafts(teacherId, List.of(schedule)).getFirst();
    }
}
