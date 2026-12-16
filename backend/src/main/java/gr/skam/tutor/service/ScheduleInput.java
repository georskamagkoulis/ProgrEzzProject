package gr.skam.tutor.service;

import java.util.Map;

import gr.skam.tutor.dto.StudentSummary;
import gr.skam.tutor.engine.ScheduleProblem;

/**
 * Everything the button needs, read from one snapshot of the database: the engine's input,
 * and the names the engine never sees, to put on its answer.
 *
 * @param problem the engine's input
 * @param studentsById every student of the teacher, with name and region
 * @param subjectNamesById every subject of the teacher
 */
record ScheduleInput(ScheduleProblem problem, Map<Long, StudentSummary> studentsById,
        Map<Long, String> subjectNamesById) {

    ScheduleInput {
        studentsById = Map.copyOf(studentsById);
        subjectNamesById = Map.copyOf(subjectNamesById);
    }
}
