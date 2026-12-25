package gr.skam.tutor.web;

import java.time.Duration;

import gr.skam.tutor.exception.FormBusyException;
import gr.skam.tutor.exception.SolverBusyException;
import gr.skam.tutor.exception.TooManyEmailsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Tells the client when to come back, as {@code RequestLimits} does for too many
 * requests from one address.
 *
 * <p>Asked before {@link ApiErrors}, which has an answer for every exception: Spring takes the
 * first class that has one, not the closest match among all of them.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class BusyAnswers {

    private static final Logger LOG = LoggerFactory.getLogger(BusyAnswers.class);
    private static final String REFUSED = "Refused: {}";

    @ExceptionHandler
    ResponseEntity<ProblemDetail> busy(SolverBusyException busy) {
        LOG.info(REFUSED, busy.getMessage());
        return comeBackAfter(busy.getRetryAfter(), ErrorCode.TOO_MANY_REQUESTS);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> formBusy(FormBusyException busy) {
        // Someone may be flooding the form: worth a look.
        LOG.warn(REFUSED, busy.getMessage());
        return comeBackAfter(roundedUp(busy.getRetryAfter()), ErrorCode.FORM_BUSY);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> tooManyEmails(TooManyEmailsException tooMany) {
        LOG.info(REFUSED, tooMany.getMessage());
        return comeBackAfter(roundedUp(tooMany.getRetryAfter()), ErrorCode.TOO_MANY_REQUESTS);
    }

    /** So that whoever waits exactly this many seconds is let in. */
    private static Duration roundedUp(Duration wait) {
        return wait.plusSeconds(1);
    }

    private static ResponseEntity<ProblemDetail> comeBackAfter(Duration wait, ErrorCode code) {
        ProblemDetail answer = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        answer.setProperty("code", code);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER,
                        Long.toString(wait.toSeconds()))
                .body(answer);
    }
}
