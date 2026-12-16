package gr.skam.tutor.engine;

/** Whether a candidate lesson of the model is a given lesson of a timetable. */
final class SameLesson {

    private SameLesson() {
        // Static helper only.
    }

    /**
     * The same subject, start, end, host region and number of students, and every student of
     * the lesson may sit in the candidate.
     */
    static boolean is(TimetableModel.Option option, PlacedLesson lesson) {
        Candidate candidate = option.candidate();
        return candidate.subjectId() == lesson.subjectId()
                && candidate.startSlot() == lesson.time().startSlot()
                && candidate.endSlot() == lesson.time().endSlot()
                && candidate.regionId() == lesson.regionId()
                && candidate.groupSize() == lesson.seats().size()
                && lesson.seats().stream()
                        .allMatch(seat -> option.seats().containsKey(seat.learnerId()));
    }
}
