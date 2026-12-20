package gr.skam.tutor.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

/**
 * Why a request failed, in the {@code code} property of every error answer. Codes, not
 * sentences: the app and the student form show their own Greek message for each.
 */
enum ErrorCode {

    /** Some fields are wrong; the {@code problems} property lists them. */
    INVALID_DATA,
    /** The request itself is wrong, such as text that is not JSON or an unknown weekday. */
    BAD_REQUEST,
    /** It does not exist, or belongs to another teacher. */
    NOT_FOUND,
    /** Students still take the subject; the {@code students} property says how many. */
    SUBJECT_IN_USE,
    /** Something the request relies on changed at the same moment; load it and try again. */
    CHANGED_MEANWHILE,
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
