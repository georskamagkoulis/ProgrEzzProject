package gr.skam.tutor.service;

import java.util.Collection;
import java.util.List;

import jakarta.mail.SendFailedException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailSendException;

/** Reads why an email could not be sent, without the messages, which may hold the address. */
final class MailFailures {

    private MailFailures() {
    }

    /**
     * Tells whether the mail server is fine and only this email cannot go, because its address
     * is malformed or was refused for good. Any other failure, such as no connection or a
     * sending limit, would most likely meet the next email too.
     */
    static boolean concernsOnlyThisEmail(MailException failure) {
        return failure instanceof MailParseException
                || refusals(failure).stream().anyMatch(MailFailures::refusesAnAddress);
    }

    private static boolean refusesAnAddress(Exception refusal) {
        return refusal instanceof SendFailedException failed
                && failed.getInvalidAddresses() != null
                && failed.getInvalidAddresses().length > 0;
    }

    /** Names the kinds of failure, for the log. */
    static String kinds(MailException failure) {
        List<String> causes = refusals(failure).stream()
                .map(refusal -> refusal.getClass().getSimpleName())
                .toList();
        return failure.getClass().getSimpleName() + ", caused by "
                + (causes.isEmpty()
                        ? failure.getMostSpecificCause().getClass().getSimpleName()
                        : String.join(", ", causes));
    }

    /** What went wrong with each message; Spring does not give it as the cause. */
    private static Collection<Exception> refusals(MailException failure) {
        return failure instanceof MailSendException send
                ? send.getFailedMessages().values() : List.of();
    }
}
