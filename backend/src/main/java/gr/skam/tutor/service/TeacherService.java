package gr.skam.tutor.service;

import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.exception.InvalidScheduleDataException;

/** Creates teacher accounts. */
public interface TeacherService {

    /**
     * Creates a teacher account.
     *
     * @param input the teacher's name and email
     * @return the new teacher's id
     * @throws InvalidScheduleDataException if a field is invalid or the email is taken
     */
    Long register(TeacherInput input);
}
