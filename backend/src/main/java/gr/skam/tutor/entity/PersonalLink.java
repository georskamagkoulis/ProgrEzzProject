package gr.skam.tutor.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * The link with which a student changes their answer, and what it showed about their email.
 *
 * @param tokenHash the hash of the link's secret part, never the part itself; {@code null}
 *                  while the student has no link
 * @param mailed whether this link went only to the student's email, so that opening it shows
 *               whose the email is; one that the teacher handed over does not
 * @param emailConfirmedAt when the student confirmed the email they have now; {@code null}
 *                         until they do
 */
@Embeddable
public record PersonalLink(
        @Column(name = "answer_token_hash", length = 64, unique = true) String tokenHash,
        @Column(name = "answer_link_mailed", nullable = false) boolean mailed,
        @Column(name = "email_confirmed_at") Instant emailConfirmedAt) {

    /** What a student starts with. */
    static final PersonalLink NONE = new PersonalLink(null, false, null);

    /** Another link in place of this one, which says nothing against a confirmed email. */
    PersonalLink replacedBy(String newTokenHash, boolean isMailed) {
        return new PersonalLink(newTokenHash, isMailed, emailConfirmedAt);
    }

    /** Whether using this link would confirm an email that is not confirmed yet. */
    boolean canConfirmEmail() {
        return mailed && emailConfirmedAt == null;
    }

    PersonalLink confirmedAt(Instant moment) {
        return canConfirmEmail() ? new PersonalLink(tokenHash, mailed, moment) : this;
    }

    /**
     * What is left when the student's email changes: the new one is not confirmed, and a link
     * mailed to the old one stops working, as the old one may have been a stranger's.
     */
    PersonalLink afterNewEmail() {
        return mailed ? NONE : new PersonalLink(tokenHash, false, null);
    }
}
