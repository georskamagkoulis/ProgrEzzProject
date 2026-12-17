package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.AdjustmentList;
import gr.skam.tutor.dto.ForbiddenTimeView;
import gr.skam.tutor.dto.LockedLessonView;
import gr.skam.tutor.entity.ForbiddenWindow;
import gr.skam.tutor.entity.LessonHome;
import gr.skam.tutor.entity.LockedLesson;
import gr.skam.tutor.entity.WeeklyInterval;

/** Puts names on the teacher's locks and forbidden times. */
final class AdjustmentViews {

    private AdjustmentViews() {
        // Static helper only.
    }

    static AdjustmentList list(NameBook names, List<LockedLesson> locks,
            List<ForbiddenWindow> forbidden) {
        return new AdjustmentList(locks(names, locks),
                forbidden.stream().map(window -> forbidden(names, window)).toList());
    }

    static List<LockedLessonView> locks(NameBook names, List<LockedLesson> locks) {
        return locks.stream().map(lock -> lock(names, lock)).toList();
    }

    private static LockedLessonView lock(NameBook names, LockedLesson lock) {
        WeeklyInterval time = lock.getInterval();
        LessonHome home = lock.getHome();
        return new LockedLessonView(lock.getId(), time.day(), time.start(), time.end(),
                names.subject(lock.getSubjectId()), names.student(home.hostStudentId()),
                names.region(home.regionId()),
                lock.getStudentIds().stream().map(names::student).toList());
    }

    private static ForbiddenTimeView forbidden(NameBook names, ForbiddenWindow window) {
        WeeklyInterval time = window.getInterval();
        return new ForbiddenTimeView(window.getId(), time.day(), time.start(), time.end(),
                names.student(window.getStudentId()), names.subject(window.getSubjectId()));
    }
}
