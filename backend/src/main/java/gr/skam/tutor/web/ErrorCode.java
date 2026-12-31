package gr.skam.tutor.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

/**
 * Why a request failed, in the {@code code} property of every error answer. Codes, not
 * sentences: the app and the student form show their own Greek message for each.
 */
public enum ErrorCode {

    /** Some fields are wrong; the {@code problems} property lists them. */
    INVALID_DATA,
    /** The request itself is wrong, such as text that is not JSON or an unknown weekday. */
    BAD_REQUEST,
    /** It does not exist, or belongs to another teacher. */
    NOT_FOUND,
    /** Students still take the subject; the {@code students} property says how many. */
    SUBJECT_IN_USE,
    /**
     * Something still needs the region: the names in {@code students} live there, or
     * {@code school}, {@code timetable} or {@code openForm} is true.
     */
    REGION_IN_USE,
    /** Something the request relies on changed at the same moment; load it and try again. */
    CHANGED_MEANWHILE,
    /** Data the timetable needs is missing; the readiness report says which. */
    NOT_READY,
    /** The timetable chosen needs rebuilding: ask the teacher, and send the choice again. */
    NEEDS_REBUILD,
    /**
     * Not even the week as it stands obeys the rules with today's data, such as the school's
     * hours: the teacher should make a new timetable.
     */
    NO_WEEK_FOUND,
    /** The teacher has as many students as allowed. */
    FORM_FULL,
    /**
     * The form took many answers in the last hour, from any address; the {@code Retry-After}
     * header says when to send the same answer again.
     */
    FORM_BUSY,
    /**
     * Too many requests from this address, for weeks being worked out, or for emails with a
     * link; the {@code Retry-After} header says when to retry.
     */
    TOO_MANY_REQUESTS,
    /** The request is larger than any real one. */
    TOO_LARGE,
    /** A fault of the server. */
    SERVER_ERROR;

    /** The code for a failure of which only the HTTP status is known. */
    static ErrorCode of(HttpStatusCode status) {
        if (status.is5xxServerError()) {
            return SERVER_ERROR;
        }
        return status.isSameCodeAs(HttpStatus.NOT_FOUND) ? NOT_FOUND : BAD_REQUEST;
    }
}
