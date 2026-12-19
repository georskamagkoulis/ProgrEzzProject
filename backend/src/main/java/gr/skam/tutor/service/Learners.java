package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.engine.Course;
import gr.skam.tutor.engine.GroupChoice;
import gr.skam.tutor.engine.Learner;
import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.Enrollment;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.TimePreference;

/** Turns stored students into the engine's form, without names or emails. */
final class Learners {

    private Learners() {
        // Static helper only.
    }

    /**
     * The student as the engine sees them. Reads lazy lists, so call it inside the transaction
     * that loaded the student. The hours for lessons made up are left out on purpose: a build
     * must never see them ({@link MakeupHoursLoader}).
     */
    static Learner of(Student student) {
        List<Course> courses = student.getEnrollments().stream()
                .map(Learners::course)
                .toList();
        // The entity keeps preferences ordered by priority (@OrderBy), first choice first.
        List<WeekWindow> preferences = student.getPreferences().stream()
                .map(TimePreference::getInterval)
                .map(ScheduleProblemLoader::window)
                .toList();
        return new Learner(student.getId(), student.getGrade().name(),
                student.getGrade().isExamYear(), student.getRegionId(), courses, preferences);
    }

    private static Course course(Enrollment enrollment) {
        // A switch over every constant: a new kind of preference fails to compile until the
        // engine is told what it means.
        GroupChoice grouping = switch (enrollment.getGroupPreference()) {
            case ALONE -> GroupChoice.ALONE;
            case GROUP -> GroupChoice.GROUP;
            case EITHER -> GroupChoice.EITHER;
        };
        return new Course(enrollment.getSubjectId(), enrollment.getLessonsPerWeek(), grouping);
    }
}
