package gr.skam.tutor.web;

import gr.skam.tutor.exception.RegionInUseException;
import gr.skam.tutor.exception.RegionUse;
import gr.skam.tutor.exception.SubjectInUseException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Tells the client what still needs something the teacher wants to delete, so that they know
 * what to change first. Asked before {@link ApiErrors}, like {@link BusyAnswers}.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class InUseAnswers {

    private static final String STUDENTS = "students";

    @ExceptionHandler
    ProblemDetail subjectInUse(SubjectInUseException inUse) {
        ProblemDetail answer = conflict(ErrorCode.SUBJECT_IN_USE);
        answer.setProperty(STUDENTS, inUse.getStudents());
        return answer;
    }

    @ExceptionHandler
    ProblemDetail regionInUse(RegionInUseException inUse) {
        RegionUse use = inUse.getUse();
        ProblemDetail answer = conflict(ErrorCode.REGION_IN_USE);
        answer.setProperty(STUDENTS, use.students());
        answer.setProperty("school", use.school());
        answer.setProperty("timetable", use.timetable());
        answer.setProperty("openForm", use.openForm());
        return answer;
    }

    private static ProblemDetail conflict(ErrorCode code) {
        ProblemDetail answer = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        answer.setProperty("code", code);
        return answer;
    }
}
