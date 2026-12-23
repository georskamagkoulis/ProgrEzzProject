package gr.skam.tutor.service;

import java.net.ConnectException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.mail.Address;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.mail.MailSendException;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps the addresses of the emails it takes, and fails in the two ways a real server does: no
 * connection, or an address it refuses. Never called inside a transaction, or the test fails.
 */
class FakeMailServer implements LetterSender {

    private final List<String> taken = new ArrayList<>();
    private final Set<String> refused = new HashSet<>();
    private boolean down;
    private int tries;

    @Override
    public void send(Letter letter) {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        tries++;
        if (down) {
            throw new MailSendException("No connection for " + letter.to(),
                    new ConnectException());
        }
        if (refused.contains(letter.to())) {
            throw new MailSendException(Map.of(letter, refusalOf(letter.to())));
        }
        taken.add(letter.to());
    }

    /** What Jakarta Mail throws when the server answers that there is no such mailbox. */
    private static SendFailedException refusalOf(String address) {
        InternetAddress invalid = new InternetAddress();
        invalid.setAddress(address);
        return new SendFailedException("Refused " + address, null, new Address[0],
                new Address[0], new Address[] {invalid});
    }

    void refuse(String address) {
        refused.add(address);
    }

    void refuseNobody() {
        refused.clear();
    }

    void setDown(boolean isDown) {
        down = isDown;
    }

    /** The addresses of the emails taken, in order. */
    List<String> takenAddresses() {
        return List.copyOf(taken);
    }

    /** How many times an email was offered, taken or not. */
    int tryCount() {
        return tries;
    }
}
