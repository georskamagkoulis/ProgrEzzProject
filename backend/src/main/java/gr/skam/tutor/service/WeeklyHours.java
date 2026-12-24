package gr.skam.tutor.service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import gr.skam.tutor.entity.SavedLesson;
import gr.skam.tutor.entity.SavedTimetable;
import gr.skam.tutor.entity.WeeklyInterval;

/**
 * One student's lessons of every week, in week order.
 *
 * @param lessons the lessons; empty if the student has none
 */
record WeeklyHours(List<Hour> lessons) {

    private static final Comparator<Hour> WEEK_ORDER = Comparator
            .comparing((Hour hour) -> hour.time().day())
            .thenComparing(hour -> hour.time().start());

    WeeklyHours {
        lessons = lessons.stream().sorted(WEEK_ORDER).toList();
    }

    /**
     * What a student must know of a lesson.
     *
     * @param groupHostId at whose home a group meets; empty for a lesson alone, always at the
     *                    student's own. Never written in an email, but a group that moves to
     *                    another home is news: the student must ask again where it is
     */
    record Hour(WeeklyInterval time, Long subjectId, Long regionId, Optional<Long> groupHostId) {

        private static Hour of(SavedLesson lesson) {
            return new Hour(lesson.getInterval(), lesson.getSubjectId(),
                    lesson.getHome().regionId(),
                    Optional.of(lesson.getHome().hostStudentId())
                            .filter(host -> lesson.getStudentIds().size() > 1));
        }

        boolean inGroup() {
            return groupHostId.isPresent();
        }

        private String summary() {
            return time.day().getValue() + " " + time.start() + "-" + time.end()
                    + " s" + subjectId + " r" + regionId
                    + groupHostId.map(host -> " g" + host).orElse("");
        }
    }

    static WeeklyHours of(Long studentId, SavedTimetable timetable) {
        return new WeeklyHours(timetable.getLessons().stream()
                .filter(lesson -> lesson.getStudentIds().contains(studentId))
                .map(Hour::of)
                .toList());
    }

    boolean isEmpty() {
        return lessons.isEmpty();
    }

    /**
     * The same text for the same hours only, to keep and compare; empty without lessons. Ids and
     * not names: a subject spelled better is no news. Changing this form would make every
     * student look untold.
     */
    String summary() {
        return lessons.stream().map(Hour::summary).collect(Collectors.joining(";"));
    }
}
