package gr.skam.tutor.service;

import java.util.List;
import java.util.Optional;

import gr.skam.tutor.dto.TimetableChoices;

/** Reads the teacher's latest build from the database, with today's names. */
interface SavedBuilds {

    /**
     * Reads the latest build: its best timetable and the alternatives, cheapest first.
     *
     * @param teacherId the teacher
     * @param bestId the best timetable the caller expects; empty for whichever is latest
     * @param setAside the locks the build set aside; those deleted since are left out
     * @return the build; empty if there is none, or its best is not {@code bestId} (a newer
     *         build replaced it)
     */
    Optional<TimetableChoices> latest(Long teacherId, Optional<Long> bestId,
            List<BuildProgress.SetAside> setAside);
}
