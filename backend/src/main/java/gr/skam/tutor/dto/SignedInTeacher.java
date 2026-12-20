package gr.skam.tutor.dto;

/**
 * Who sent a request, known from their token. The only place the API takes a teacher's id
 * from: never from a path or a body.
 *
 * @param teacherId the teacher
 * @param sessionId the device they are signed in on
 */
public record SignedInTeacher(Long teacherId, Long sessionId) {
}
