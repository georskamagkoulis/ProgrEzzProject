package gr.skam.tutor.web;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import gr.skam.tutor.service.LoginCodeSender;

/** Stands in for the teachers' mailboxes: keeps the codes that were sent. */
final class CodeInbox implements LoginCodeSender {

    private static final long MAX_WAIT_SECONDS = 10;

    private final BlockingQueue<Mail> mails = new LinkedBlockingQueue<>();

    /** One code, as it was handed over. */
    private record Mail(String email, String code) {
    }

    @Override
    public void send(String email, String code) {
        mails.add(new Mail(email, code));
    }

    /** Returns the next code, which must be for this address; it is sent on another thread. */
    String next(String expectedEmail) throws InterruptedException {
        Mail mail = mails.poll(MAX_WAIT_SECONDS, TimeUnit.SECONDS);
        if (mail == null || !mail.email().equals(expectedEmail)) {
            throw new AssertionError("Expected a code for " + expectedEmail + ", got " + mail);
        }
        return mail.code();
    }
}
