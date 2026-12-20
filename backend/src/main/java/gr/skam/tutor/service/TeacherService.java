package gr.skam.tutor.service;

import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.dto.TeacherProfile;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;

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

    /**
     * Returns a teacher's own account.
     *
     * @param teacherId the teacher; must not be {@code null}
     * @return the account
     * @throws NullPointerException if {@code teacherId} is {@code null}
     * @throws ResourceNotFoundException if there is no such teacher
     */
    TeacherProfile profile(Long teacherId);
}
