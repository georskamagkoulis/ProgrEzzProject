package gr.skam.tutor.service;

import java.time.Clock;

import gr.skam.tutor.repository.TeacherRepository;
import gr.skam.tutor.repository.WeekLessonChangeRepository;
import org.springframework.boot.test.context.TestComponent;

/**
 * The teaching week service with another clock than the fixed one of the other beans. Not a
 * bean, so it has no transaction of its own: only for tests that run inside one.
 */
@TestComponent
class LaterTeachingWeeks {

    private final TeacherRepository teachers;
    private final WeekLessonsReader lessons;
    private final WeekLessonChangeRepository changes;
    private final TeacherNames names;

    LaterTeachingWeeks(TeacherRepository teachers, WeekLessonsReader lessons,
            WeekLessonChangeRepository changes, TeacherNames names) {
        this.teachers = teachers;
        this.lessons = lessons;
        this.changes = changes;
        this.names = names;
    }

    TeachingWeekService at(Clock clock) {
        return new DefaultTeachingWeekService(teachers, lessons, changes, names, clock);
    }
}
