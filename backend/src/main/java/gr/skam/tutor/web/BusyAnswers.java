package gr.skam.tutor.web;

import java.time.Duration;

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

    @ExceptionHandler
    ResponseEntity<ProblemDetail> busy(SolverBusyException busy) {
        return comeBackAfter(busy.getRetryAfter(), busy);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> tooManyEmails(TooManyEmailsException tooMany) {
        // Rounded up, so that whoever waits exactly this long is let in.
        return comeBackAfter(tooMany.getRetryAfter().plusSeconds(1), tooMany);
    }

    private static ResponseEntity<ProblemDetail> comeBackAfter(Duration wait,
            RuntimeException refusal) {
        LOG.info("Refused: {}", refusal.getMessage());
        ProblemDetail answer = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        answer.setProperty("code", ErrorCode.TOO_MANY_REQUESTS);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER,
                        Long.toString(wait.toSeconds()))
                .body(answer);
    }
}
