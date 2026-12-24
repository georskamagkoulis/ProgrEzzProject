package gr.skam.tutor.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import gr.skam.tutor.dto.HoursNews;
import gr.skam.tutor.dto.SeenHoursNews;
import gr.skam.tutor.dto.StudentToTell;
import gr.skam.tutor.exception.TimetablesChangedException;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultHoursNewsService implements HoursNewsService {

    private final TeacherRepository teachers;
    private final HoursNewsReader reader;
    private final HoursMail mail;

    DefaultHoursNewsService(TeacherRepository teachers, HoursNewsReader reader, HoursMail mail) {
        this.teachers = teachers;
        this.reader = reader;
        this.mail = mail;
    }

    /** Repeatable read: the timetable, the students and what they know are of one moment. */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HoursNews news(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        HoursNewsReader.Found found = reader.read(teacherId);
        Map<Boolean, List<StudentToTell>> byConfirmed = found.untold().stream()
                .collect(Collectors.partitioningBy(
                        untold -> untold.student().isEmailConfirmed(),
                        Collectors.mapping(DefaultHoursNewsService::toTell,
                                Collectors.toList())));
        return new HoursNews(found.timetable().getId(), found.timetable().needsRebuild(),
                byConfirmed.get(true), byConfirmed.get(false));
    }

    private static StudentToTell toTell(HoursNewsReader.Untold untold) {
        return new StudentToTell(untold.student().getId(), untold.student().getFullName(),
                !untold.hours().isEmpty());
    }

    @Override
    public void send(Long teacherId, SeenHoursNews seen) {
        Objects.requireNonNull(seen, "seen");
        // Before reading: a second press waits here, and then finds nobody left to tell.
        Teachers.lock(teachers, teacherId);
        HoursNewsReader.Found found = reader.read(teacherId);
        List<HoursNewsReader.Untold> toEmail = found.untold().stream()
                .filter(untold -> untold.student().isEmailConfirmed())
                .toList();
        Set<Long> ids = toEmail.stream()
                .map(untold -> untold.student().getId())
                .collect(Collectors.toUnmodifiableSet());
        if (!found.timetable().getId().equals(seen.timetableId())
                || found.timetable().needsRebuild() != seen.needsRebuild()
                || !ids.equals(Set.copyOf(seen.studentIds()))) {
            throw new TimetablesChangedException("not the students to email that were seen");
        }
        mail.send(teacherId, toEmail);
    }
}
