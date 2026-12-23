package gr.skam.tutor.web;

import gr.skam.tutor.exception.SolverBusyException;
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
 * Tells the client to come back in a moment, as {@code RequestLimits} does for too many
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
        LOG.info("Refused: {}", busy.getMessage());
        ProblemDetail answer = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        answer.setProperty("code", ErrorCode.TOO_MANY_REQUESTS);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER,
                        Long.toString(busy.getRetryAfter().toSeconds()))
                .body(answer);
    }
}
