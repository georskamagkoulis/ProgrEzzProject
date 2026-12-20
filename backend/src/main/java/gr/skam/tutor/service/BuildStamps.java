package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;

import gr.skam.tutor.entity.BuildStamp;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Component;

/** Marks when a teacher's data is read for the engine. Runs inside the caller's transaction. */
@Component
class BuildStamps {

    private final TeacherRepository teachers;
    private final Clock clock;

    BuildStamps(TeacherRepository teachers, Clock clock) {
        this.teachers = teachers;
        this.clock = clock;
    }

    /**
     * Call it in the transaction that reads the data, so that the versions are of the same
     * snapshot: an answer a student changes later, also while the solver runs, has a newer one.
     *
     * @return now, with the teacher's versions; 0 for an unknown teacher, whom the readiness
     *         check refuses
     */
    BuildStamp now(Long teacherId) {
        Instant now = clock.instant();
        return teachers.findById(teacherId)
                .map(teacher -> new BuildStamp(now, teacher.getAdjustmentsVersion(),
                        teacher.getAnswersVersion()))
                .orElseGet(() -> new BuildStamp(now, 0, 0));
    }
}
