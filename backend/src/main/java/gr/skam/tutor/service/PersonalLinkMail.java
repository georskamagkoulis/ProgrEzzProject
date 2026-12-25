package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;

import gr.skam.tutor.dto.AnswerLink;
import gr.skam.tutor.entity.EmailTopic;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.exception.TooManyEmailsException;
import org.springframework.stereotype.Component;

/**
 * Emails students their personal link. Each email makes a new link, as only a hash of the old
 * one is stored, and the old one stops working. Needs a transaction with the teacher's row
 * locked.
 *
 * <p>Anyone with a teacher's form can make it write to any address, so {@link EmailLimits} says
 * how many leave because of it. After that nothing is sent and the last link stays; the page
 * says the same as always. The emails hold nothing that was typed in the form, or a stranger
 * could use them to send words of their own.
 */
@Component
class PersonalLinkMail {

    private static final String CONFIRM = """
            Άνοιξε το link και πάτα «Επιβεβαίωση», για να ξέρουμε ότι το email σου γράφτηκε
            σωστά. Χωρίς αυτό δεν μπορούμε να σου στείλουμε την ώρα του μαθήματος.""";
    private static final String WARNING = """
            Με το ίδιο link βλέπεις και αλλάζεις τις ώρες σου. Μην το δώσεις σε άλλους, γιατί
            ανοίγει τα στοιχεία σου.

            Αν δεν κάνεις μάθημα εδώ, κάποιος έγραψε το email σου κατά λάθος. Μην πατήσεις
            τίποτα και σβήσε αυτό το μήνυμα.""";
    private static final String SUBJECT = "Το προσωπικό σου link για τα ιδιαίτερα";

    private final AnswerLinks links;
    private final Outbox outbox;
    private final PublicUrl publicUrl;
    private final EmailLimits limits;
    private final Clock clock;

    PersonalLinkMail(AnswerLinks links, Outbox outbox, PublicUrl publicUrl, EmailLimits limits,
            Clock clock) {
        this.links = links;
        this.outbox = outbox;
        this.publicUrl = publicUrl;
        this.limits = limits;
        this.clock = clock;
    }

    /** To a student whose answer was just saved. */
    void welcome(Long teacherId, Student student) {
        answer(teacherId, student, "Οι ώρες που έγραψες έφτασαν.");
    }

    /** To a student whose email is stored already: the answer sent now was not kept. */
    void alreadyAnswered(Long teacherId, Student student) {
        answer(teacherId, student, """
                Συμπληρώθηκε η φόρμα με αυτό το email, αλλά υπάρχουν ήδη στοιχεία και ώρες για
                εσένα. Αυτά ισχύουν: όσα στάλθηκαν τώρα δεν κρατήθηκαν. Δες από το link τι
                υπάρχει, και άλλαξε ό,τι δεν είναι σωστό. Αν είχες άλλο link, δεν ισχύει πια.

                Αν κάνει μάθημα και άλλος με το ίδιο email, ας βάλει στη φόρμα ένα δικό του.""");
    }

    /**
     * Because the teacher asked for it.
     *
     * @throws TooManyEmailsException if they asked too often today; the last link stays
     */
    void askedByTheTeacher(Long teacherId, Student student) {
        limits.countFromTeacher(teacherId, student.getId(), student.getEmail());
        put(student, "Ο καθηγητής ή η καθηγήτριά σου σου στέλνει το προσωπικό σου link. Αν είχες "
                + "άλλο, δεν ισχύει πια.", clock.instant());
    }

    /**
     * A new link for the teacher to hand over. An email still waiting to leave holds the old
     * one, which stops working: it is forgotten.
     */
    AnswerLink handOver(Student student) {
        outbox.forget(student, EmailTopic.PERSONAL_LINK);
        return links.giveTo(student);
    }

    private void answer(Long teacherId, Student student, String news) {
        limits.countFromForm(teacherId, student.getId(), student.getEmail(),
                        !student.hasLink())
                .ifPresent(leavesAt -> put(student, news, leavesAt));
    }

    private void put(Student student, String news, Instant leavesAt) {
        String link = publicUrl.personalLink(links.emailTo(student).token());
        outbox.put(student, EmailTopic.PERSONAL_LINK, SUBJECT, String.join("\n\n",
                "Γεια σου,",
                "Για τα ιδιαίτερα με: " + student.getTeacherName() + "\n" + news,
                student.isEmailConfirmed() ? "Το link σου:" : CONFIRM,
                link,
                WARNING), leavesAt);
    }
}
