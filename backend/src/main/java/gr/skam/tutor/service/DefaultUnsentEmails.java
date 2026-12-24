package gr.skam.tutor.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import gr.skam.tutor.dto.UnsentEmail;
import gr.skam.tutor.repository.OutgoingEmailRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class DefaultUnsentEmails implements UnsentEmails {

    private final OutgoingEmailRepository emails;
    private final Clock clock;

    DefaultUnsentEmails(OutgoingEmailRepository emails, Clock clock) {
        this.emails = emails;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UnsentEmail> of(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return emails.findUnsent(teacherId, WeekDates.mondayOf(LocalDate.now(clock)).toString());
    }
}
