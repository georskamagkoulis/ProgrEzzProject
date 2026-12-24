package gr.skam.tutor.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.SeenWeekNews;
import gr.skam.tutor.dto.StudentInWeek;
import gr.skam.tutor.dto.WeekNews;
import gr.skam.tutor.exception.WeekChangedException;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultWeekNewsService implements WeekNewsService {

    private final TeacherRepository teachers;
    private final WeekNewsReader reader;
    private final WeekMail mail;
    private final Clock clock;

    DefaultWeekNewsService(TeacherRepository teachers, WeekNewsReader reader, WeekMail mail,
            Clock clock) {
        this.teachers = teachers;
        this.reader = reader;
        this.mail = mail;
        this.clock = clock;
    }

    /** Repeatable read: the weeks, the students and what they know are of one moment. */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<WeekNews> news(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return reader.read(teacherId, LocalDateTime.now(clock)).stream()
                .map(DefaultWeekNewsService::news)
                .toList();
    }

    private static WeekNews news(WeekNewsReader.Found found) {
        Map<Boolean, List<StudentInWeek>> byConfirmed = found.untold().stream()
                .collect(Collectors.partitioningBy(
                        untold -> untold.student().isEmailConfirmed(),
                        Collectors.mapping(untold -> new StudentInWeek(untold.student().getId(),
                                        untold.student().getFullName(),
                                        !untold.week().changes().isEmpty()),
                                Collectors.toList())));
        return new WeekNews(found.weekStart(), byConfirmed.get(true), byConfirmed.get(false));
    }

    @Override
    public void send(Long teacherId, SeenWeekNews seen) {
        Objects.requireNonNull(seen, "seen");
        // Before reading: a second press, or a week being confirmed, comes wholly before or after.
        Teachers.lock(teachers, teacherId);
        List<WeekNewsReader.Untold> toEmail = reader.read(teacherId, LocalDateTime.now(clock))
                .stream()
                .filter(found -> found.weekStart().equals(seen.weekStart()))
                .flatMap(found -> found.untold().stream())
                .filter(untold -> untold.student().isEmailConfirmed())
                .toList();
        Set<Long> ids = toEmail.stream()
                .map(untold -> untold.student().getId())
                .collect(Collectors.toUnmodifiableSet());
        if (!ids.equals(Set.copyOf(seen.studentIds()))) {
            throw new WeekChangedException(seen.weekStart());
        }
        mail.send(teacherId, seen.weekStart(), toEmail);
    }
}
