package gr.skam.tutor.web;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import gr.skam.tutor.engine.NoScheduleFoundException;
import gr.skam.tutor.exception.DataProblem;
import gr.skam.tutor.exception.FormFullException;
import gr.skam.tutor.exception.FormPausedException;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.RebuildNeededException;
import gr.skam.tutor.exception.ResourceNotFoundException;
import gr.skam.tutor.exception.ScheduleNotReadyException;
import gr.skam.tutor.exception.SubjectInUseException;
import gr.skam.tutor.exception.TimetablesChangedException;
import gr.skam.tutor.exception.WeekChangedException;
import jakarta.validation.ConstraintViolation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every exception of a controller into the same kind of answer: a problem document
 * (RFC 9457) with an {@link ErrorCode}. Messages of exceptions never leave the server: they
 * hold ids and text typed by others.
 *
 * <p>Runs after the transaction of the service has ended, which matters in PostgreSQL: a
 * refused insert leaves the transaction unusable. A missing or wrong token never gets here;
 * the security filters answer 401 or 403 with an empty body.
 */
@RestControllerAdvice
class ApiErrors extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);

    /**
     * The code of each refusal handled by {@link #refused}; built or changed by another
     * request meanwhile means: read again and decide again.
     */
    // Visible for testing: RefusalCodesTest checks it against the handler's list.
    static final Map<Class<? extends RuntimeException>, ErrorCode> REFUSALS = Map.of(
            FormPausedException.class, ErrorCode.FORM_PAUSED,
            FormFullException.class, ErrorCode.FORM_FULL,
            ScheduleNotReadyException.class, ErrorCode.NOT_READY,
            RebuildNeededException.class, ErrorCode.NEEDS_REBUILD,
            TimetablesChangedException.class, ErrorCode.CHANGED_MEANWHILE,
            WeekChangedException.class, ErrorCode.CHANGED_MEANWHILE,
            // Only from a week: a build tells its own failure in its status.
            NoScheduleFoundException.class, ErrorCode.NO_WEEK_FOUND);

    @ExceptionHandler
    ProblemDetail invalidData(InvalidScheduleDataException invalid) {
        return invalidData(invalid.getProblems());
    }

    @ExceptionHandler
    ProblemDetail notFound(ResourceNotFoundException missing) {
        LOG.debug("Refused: {}", missing.getMessage());
        return problem(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND);
    }

    @ExceptionHandler
    ProblemDetail subjectInUse(SubjectInUseException inUse) {
        ProblemDetail answer = problem(HttpStatus.CONFLICT, ErrorCode.SUBJECT_IN_USE);
        answer.setProperty("students", inUse.getStudents());
        return answer;
    }

    /** Refusals the client can act on; their messages hold ids only. */
    @ExceptionHandler({FormFullException.class, FormPausedException.class,
            ScheduleNotReadyException.class, RebuildNeededException.class,
            TimetablesChangedException.class, WeekChangedException.class,
            NoScheduleFoundException.class})
    ProblemDetail refused(RuntimeException refusal) {
        // By exact class: a refusal handled here with no code is a bug, and fails loudly.
        ErrorCode code = Optional.ofNullable(REFUSALS.get(refusal.getClass()))
                .orElseThrow(() -> new IllegalStateException(
                        "No code for " + refusal.getClass().getName(), refusal));
        // A paused or full form may be someone trying emails: worth a look in the log.
        if (code == ErrorCode.FORM_PAUSED || code == ErrorCode.FORM_FULL) {
            LOG.warn("Refused: {}", refusal.getMessage());
        } else {
            LOG.info("Refused: {}", refusal.getMessage());
        }
        return problem(HttpStatus.CONFLICT, code);
    }

    @ExceptionHandler
    ProblemDetail refusedByTheDatabase(DataIntegrityViolationException refused) {
        Optional<DataProblem> duplicate = ConstraintConflict.duplicate(refused);
        if (duplicate.isPresent()) {
            return invalidData(List.of(duplicate.get()));
        }
        if (ConstraintConflict.isFromAnotherRequest(refused)) {
            return problem(HttpStatus.CONFLICT, ErrorCode.CHANGED_MEANWHILE);
        }
        // Without the exception: its message repeats the refused value, such as a name.
        LOG.error("The database refused a value: {}, constraint '{}'",
                refused.getMostSpecificCause().getClass().getName(),
                ConstraintConflict.constraintName(refused));
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.SERVER_ERROR);
    }

    /** Everything not foreseen: logged in full here, and nothing about it in the answer. */
    @ExceptionHandler
    ProblemDetail unexpected(Exception unforeseen) {
        LOG.error("Request failed", unforeseen);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.SERVER_ERROR);
    }

    /** Bodies checked by Spring itself, with {@code @Valid}; services check the others. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException invalid, HttpHeaders headers, HttpStatusCode status,
            WebRequest request) {
        List<DataProblem> problems = invalid.getFieldErrors().stream()
                .map(error -> DataProblem.of(error.unwrap(ConstraintViolation.class)))
                .toList();
        return new ResponseEntity<>(invalidData(problems), headers, status);
    }

    /** Spring's own exceptions, such as unreadable JSON: the status stays, the text goes. */
    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        return new ResponseEntity<>(problem(status, ErrorCode.of(status)), headers, status);
    }

    private static ProblemDetail invalidData(List<DataProblem> problems) {
        ProblemDetail answer = problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_DATA);
        answer.setProperty("problems", problems);
        return answer;
    }

    private static ProblemDetail problem(HttpStatusCode status, ErrorCode code) {
        ProblemDetail answer = ProblemDetail.forStatus(status);
        answer.setProperty("code", code);
        return answer;
    }
}
