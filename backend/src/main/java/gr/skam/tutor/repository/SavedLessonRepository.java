package gr.skam.tutor.repository;

import java.util.Optional;

import gr.skam.tutor.entity.SavedLesson;
import org.springframework.data.repository.Repository;

/** Reads single lessons of saved timetables; they are written with their timetable. */
public interface SavedLessonRepository extends Repository<SavedLesson, Long> {

    /**
     * Finds a lesson of one of a teacher's saved timetables.
     *
     * @param id the lesson's id
     * @param teacherId the teacher's id
     * @return the lesson, or empty if there is none with that id or it is another teacher's
     */
    Optional<SavedLesson> findByIdAndTimetableTeacherId(Long id, Long teacherId);
}
