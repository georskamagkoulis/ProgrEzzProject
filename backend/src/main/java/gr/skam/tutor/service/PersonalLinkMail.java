package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import gr.skam.tutor.entity.EmailTopic;
import gr.skam.tutor.entity.Student;
import org.springframework.stereotype.Component;

/**
 * Emails students their personal link. Each email makes a new link, as only a hash of the old
 * one is stored, and the old one stops working. Needs a transaction with the teacher's row
 * locked.
 *
 * <p>Anyone with a teacher's form can make it write to any address, so each student gets at most
 * {@link #ANSWERS_A_DAY} emails a day because of the form. After that nothing is sent and the
 * last link stays; the page says the same as always. The emails hold nothing that was typed in
 * the form, or a stranger could use them to send words of their own.
 *
 * <p>The days are kept in memory, per student, so a restart forgets them. The map is this
 * singleton's only mutable state, safe across threads; days that ended are removed.
 */
@Component
class PersonalLinkMail {

    /** Enough for a student who fills in the form again after losing the first email. */
    static final int ANSWERS_A_DAY = 3;

    private static final Duration DAY = Duration.ofHours(24);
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
    private final Clock clock;
    private final Map<Long, Day> daysByStudent = new ConcurrentHashMap<>();

    PersonalLinkMail(AnswerLinks links, Outbox outbox, PublicUrl publicUrl, Clock clock) {
        this.links = links;
        this.outbox = outbox;
        this.publicUrl = publicUrl;
        this.clock = clock;
    }

    /** The emails one student got because of the form, since the first of the day. */
    private record Day(Instant end, int emails) {
    }

    /** To a student whose answer was just saved. */
    void welcome(Student student) {
        answer(student, "Οι ώρες που έγραψες έφτασαν.");
    }

    /** To a student whose email is stored already: the answer sent now was not kept. */
    void alreadyAnswered(Student student) {
        answer(student, """
                Συμπληρώθηκε η φόρμα με αυτό το email, αλλά υπάρχουν ήδη στοιχεία και ώρες για
                εσένα. Αυτά ισχύουν: όσα στάλθηκαν τώρα δεν κρατήθηκαν. Δες από το link τι
                υπάρχει, και άλλαξε ό,τι δεν είναι σωστό. Αν είχες άλλο link, δεν ισχύει πια.

                Αν κάνει μάθημα και άλλος με το ίδιο email, ας βάλει στη φόρμα ένα δικό του.""");
    }

    /** Because the teacher asked for it. Not counted: the teacher is signed in. */
    void askedByTheTeacher(Student student) {
        put(student, "Ο καθηγητής ή η καθηγήτριά σου σου στέλνει το προσωπικό σου link. Αν είχες "
                + "άλλο, δεν ισχύει πια.");
    }

    private void answer(Student student, String news) {
        if (countToday(student.getId())) {
            put(student, news);
        }
    }

    private void put(Student student, String news) {
        String link = publicUrl.personalLink(links.emailTo(student).token());
        outbox.put(student, EmailTopic.PERSONAL_LINK, SUBJECT, String.join("\n\n",
                "Γεια σου,",
                "Για τα ιδιαίτερα με: " + student.getTeacherName() + "\n" + news,
                student.isEmailConfirmed() ? "Το link σου:" : CONFIRM,
                link,
                WARNING));
    }

    /** Counts one more email; {@code false} if the student had all those of the day. */
    private boolean countToday(Long studentId) {
        Instant now = clock.instant();
        daysByStudent.values().removeIf(day -> !day.end().isAfter(now));
        Day today = daysByStudent.merge(studentId, new Day(now.plus(DAY), 1),
                (day, first) -> new Day(day.end(), day.emails() + 1));
        return today.emails() <= ANSWERS_A_DAY;
    }
}
