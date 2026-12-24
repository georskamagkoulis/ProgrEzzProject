package gr.skam.tutor.service;

import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import gr.skam.tutor.entity.EmailKind;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.ToldHours;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.repository.ToldHoursRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the emails with the weekly hours, and records what each student was told. Runs in the
 * caller's transaction, so an email and its record are saved together or not at all.
 *
 * <p>The subject line says nothing of the hours: it shows on a locked phone. A lesson in a group
 * is told with its region only, never at whose home it is.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class HoursMail {

    private static final Locale GREEK = Locale.forLanguageTag("el");
    private static final String SUBJECT = "Οι ώρες σου για τα ιδιαίτερα";
    // Holds for a first email too: whether an earlier one arrived is never certain.
    private static final String HOURS = """
            Αυτές είναι οι ώρες σου, κάθε εβδομάδα. Αν σου είχαμε στείλει άλλες, δεν ισχύουν
            πια.""";
    private static final String NO_HOURS = """
            Δεν έχεις πια μάθημα στο εβδομαδιαίο πρόγραμμα. Οι ώρες που σου είχαμε στείλει δεν
            ισχύουν.""";
    private static final String WHOSE_HOME = """
            Για τα ομαδικά μαθήματα, ρώτα τον καθηγητή ή την καθηγήτριά σου σε ποιο σπίτι
            γίνονται, ακόμα και αν η ώρα είναι ίδια με πριν: μπορεί να άλλαξε το σπίτι.""";
    private static final String QUESTIONS = """
            Αν κάτι δεν σου ταιριάζει, μίλησε με τον καθηγητή ή την καθηγήτριά σου.""";

    private final Outbox outbox;
    private final ToldHoursRepository told;
    private final TeacherNames names;

    HoursMail(Outbox outbox, ToldHoursRepository told, TeacherNames names) {
        this.outbox = outbox;
        this.told = told;
        this.names = names;
    }

    /** Emails each of a teacher's students their hours; the caller checked their addresses. */
    void send(Long teacherId, List<HoursNewsReader.Untold> students) {
        NameBook nameBook = names.of(teacherId);
        for (HoursNewsReader.Untold untold : students) {
            Student student = untold.student();
            outbox.put(student, EmailKind.WEEKLY_HOURS, SUBJECT, String.join("\n\n",
                    "Γεια σου,",
                    "Για τα ιδιαίτερα με: " + student.getTeacherName(),
                    news(untold.hours(), nameBook),
                    QUESTIONS));
            told.save(new ToldHours(student, untold.hours().summary()));
        }
    }

    private static String news(WeeklyHours hours, NameBook names) {
        if (hours.isEmpty()) {
            return NO_HOURS;
        }
        String lines = hours.lessons().stream()
                .map(hour -> line(hour, names))
                .collect(Collectors.joining("\n"));
        String news = HOURS + "\n\n" + lines;
        return hours.lessons().stream().anyMatch(WeeklyHours.Hour::inGroup)
                ? news + "\n\n" + WHOSE_HOME : news;
    }

    /** For example {@code Τρίτη 17:00-18:30: Αρχαία, σε ομάδα (Γαλάτσι)}. */
    private static String line(WeeklyHours.Hour hour, NameBook names) {
        WeeklyInterval time = hour.time();
        return time.day().getDisplayName(TextStyle.FULL_STANDALONE, GREEK) + " " + time.start()
                + "-" + time.end() + ": " + names.subject(hour.subjectId())
                + (hour.inGroup() ? ", σε ομάδα" : "")
                + " (" + names.region(hour.regionId()) + ")";
    }
}
