package gr.skam.tutor.service;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import gr.skam.tutor.engine.WeekWindow;
import gr.skam.tutor.entity.EmailTopic;
import gr.skam.tutor.entity.Student;
import gr.skam.tutor.entity.ToldWeek;
import gr.skam.tutor.repository.ToldWeekRepository;
import gr.skam.tutor.service.WeekLessonsReader.WeekLesson;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the emails with the changes of one week, and records what each student was told, as
 * {@link HoursMail} does for the hours of every week. Each email tells all the changes the
 * student has that week, so it holds whether an earlier one arrived or not. The home is not
 * told: a change never moves a lesson to another one.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class WeekMail {

    private static final String SUBJECT = "Αλλαγή σε μία εβδομάδα στα ιδιαίτερα";
    private static final int DAYS_TO_SUNDAY = 6;

    private final Outbox outbox;
    private final ToldWeekRepository told;
    private final TeacherNames names;

    WeekMail(Outbox outbox, ToldWeekRepository told, TeacherNames names) {
        this.outbox = outbox;
        this.told = told;
        this.names = names;
    }

    /** Emails each of a teacher's students their week; the caller checked their addresses. */
    void send(Long teacherId, LocalDate weekStart, List<WeekNewsReader.Untold> students) {
        NameBook nameBook = names.of(teacherId);
        for (WeekNewsReader.Untold untold : students) {
            Student student = untold.student();
            outbox.put(student, EmailTopic.changesOf(weekStart), SUBJECT,
                    MailText.letter(student, news(untold.week(), nameBook)));
            told.save(new ToldWeek(student, weekStart, untold.week().summary(),
                    untold.mattersUntil()));
        }
    }

    private static String news(StudentWeek week, NameBook names) {
        LocalDate monday = week.weekStart();
        String dates = date(monday) + " - " + date(monday.plusDays(DAYS_TO_SUNDAY));
        List<WeekLesson> changes = week.changes();
        if (changes.isEmpty()) {
            return "Οι αλλαγές που σου είχαμε στείλει για την εβδομάδα " + dates
                    + " δεν ισχύουν πια. " + usual(week, names);
        }
        return "Μόνο για την εβδομάδα " + dates + " αλλάζουν αυτά:\n\n"
                + changes.stream()
                        .map(lesson -> line(lesson, monday, names))
                        .collect(Collectors.joining("\n"))
                + "\n\nΑν σου είχαμε στείλει άλλες αλλαγές για αυτή την εβδομάδα, δεν ισχύουν πια.";
    }

    /**
     * The lessons themselves, and not "as usual": after another timetable the student may not
     * know yet what is usual.
     */
    private static String usual(StudentWeek week, NameBook names) {
        if (week.lessons().isEmpty()) {
            return "Δεν έχεις μάθημα εκείνη την εβδομάδα.";
        }
        return "Τα μαθήματά σου εκείνη την εβδομάδα:\n\n" + week.lessons().stream()
                .map(lesson -> names.subject(lesson.usual().subjectId()) + ", "
                        + moment(lesson.usual().time(), week.weekStart()))
                .collect(Collectors.joining("\n"));
    }

    /** For example {@code Αρχαία, Τρίτη 8/9 17:00-18:00: θα γίνει Παρασκευή 11/9 10:00-11:00}. */
    private static String line(WeekLesson lesson, LocalDate monday, NameBook names) {
        return names.subject(lesson.usual().subjectId()) + ", "
                + moment(lesson.usual().time(), monday) + ": "
                + lesson.thisWeek()
                        .map(held -> "θα γίνει " + moment(held.time(), monday))
                        .orElse("δεν θα γίνει");
    }

    private static String moment(WeekWindow time, LocalDate monday) {
        return MailText.day(time.day()) + " "
                + date(WeekDates.startOf(monday, time).toLocalDate()) + " "
                + time.start() + "-" + time.end();
    }

    private static String date(LocalDate date) {
        return date.getDayOfMonth() + "/" + date.getMonthValue();
    }
}
