package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.LessonTime;
import gr.skam.tutor.dto.RearrangedWeek;
import gr.skam.tutor.dto.SeenWeek;
import gr.skam.tutor.dto.TimetableLesson;

/** What a teacher saw of a proposal, as the app would send it back. */
final class SeenWeeks {

    private SeenWeeks() {
        // Static helper only.
    }

    /** What the app sends back to confirm this proposal. */
    static SeenWeek seen(RearrangedWeek proposal) {
        return new SeenWeek(proposal.before(), timesOf(proposal.lessons()));
    }

    /** When each of these lessons takes place. */
    static List<LessonTime> timesOf(List<TimetableLesson> lessons) {
        return lessons.stream()
                .map(lesson -> new LessonTime(lesson.id(), lesson.day(), lesson.start(),
                        lesson.end()))
                .toList();
    }
}
