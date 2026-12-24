package gr.skam.tutor.service;

import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.Locale;

import gr.skam.tutor.entity.Student;

/** What the emails about lessons have in common. */
final class MailText {

    private static final Locale GREEK = Locale.forLanguageTag("el");
    private static final String QUESTIONS = """
            Αν κάτι δεν σου ταιριάζει, μίλησε με τον καθηγητή ή την καθηγήτριά σου.""";

    private MailText() {
        // Static helper only.
    }

    /** A whole email around its news. */
    static String letter(Student student, String news) {
        return String.join("\n\n", "Γεια σου,",
                "Για τα ιδιαίτερα με: " + student.getTeacherName(), news, QUESTIONS);
    }

    /** For example {@code Τρίτη}. */
    static String day(DayOfWeek day) {
        return day.getDisplayName(TextStyle.FULL_STANDALONE, GREEK);
    }
}
