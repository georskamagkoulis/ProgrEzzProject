package gr.skam.tutor.entity;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * What an email to a student is about. A newer one replaces those of the same topic still
 * waiting: the changes of one week say nothing of another week's.
 *
 * @param kind the kind
 * @param week the Monday of the week it is about, as {@code yyyy-MM-dd}; empty if none
 */
@Embeddable
public record EmailTopic(
        @Enumerated(EnumType.STRING)
        @Column(name = "kind", nullable = false, updatable = false, length = 20)
        EmailKind kind,
        @Column(name = "about_week", nullable = false, updatable = false, length = 10)
        String week) {

    /** The topic of the emails with the student's personal link. */
    public static final EmailTopic PERSONAL_LINK = new EmailTopic(EmailKind.PERSONAL_LINK, "");

    /** The topic of the emails with the hours of every week. */
    public static final EmailTopic WEEKLY_HOURS = new EmailTopic(EmailKind.WEEKLY_HOURS, "");

    /**
     * The topic of the emails with the changes of one week.
     *
     * @param weekStart the Monday of the week; must not be {@code null}
     * @return the topic, equal for the same week
     */
    public static EmailTopic changesOf(LocalDate weekStart) {
        return new EmailTopic(EmailKind.WEEK_CHANGES, weekStart.toString());
    }
}
