package gr.skam.tutor.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import gr.skam.tutor.entity.LoginCode;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.repository.LoginCodeRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The stored codes of each teacher. Every method is one transaction that locks the teacher's
 * row before it reads or counts codes, so that many requests sent at the same moment are
 * counted one by one.
 */
@Component
@Transactional
class LoginCodes {

    private static final Duration LIMIT_PERIOD = Duration.ofHours(24);
    // Three times what one address or IPv6 site may ask for (RequestLimits), so that a stranger
    // at one connection cannot use up the codes of a teacher. At two or more they still can.
    private static final int MAX_IN_PERIOD = 30;

    private final TeacherRepository teachers;
    private final LoginCodeRepository codes;
    private final ApplicationEventPublisher events;

    LoginCodes(TeacherRepository teachers, LoginCodeRepository codes,
            ApplicationEventPublisher events) {
        this.teachers = teachers;
        this.codes = codes;
        this.events = events;
    }

    /**
     * Stores a code and has it sent. Does nothing for an address without an account, or if the
     * teacher was sent too many codes in a day. The codes of other requests stay as they are.
     */
    void issue(LoginCodeIssued message, String requestHash, String codeHash, Instant now) {
        lockByEmail(message.email())
                .filter(teacherId -> mayHaveAnother(teacherId, now))
                .ifPresent(teacherId -> {
                    codes.save(new LoginCode(teacherId, requestHash, codeHash, now));
                    events.publishEvent(message);
                });
    }

    /**
     * Uses one try of the code that a request asked for. Nobody else's tries count: they do
     * not have the secret of the request.
     *
     * @return the code to compare with; empty if there is none that can still be tried
     */
    Optional<LoginCode> takeTry(String requestHash, Instant now) {
        return codes.findTeacherIdByRequestHash(requestHash)
                .flatMap(teachers::lockById)
                .flatMap(teacher -> codes.findByRequestHash(requestHash))
                .filter(code -> code.tryAt(now));
    }

    /**
     * Turns a code that was typed correctly into the right to open one session. Deletes the
     * teacher's other codes too, so none is left to be guessed; a second device that was waiting
     * to sign in asks again.
     *
     * @return {@code false} if another device was faster with the same code
     */
    boolean redeem(LoginCode code) {
        teachers.lockById(code.getTeacherId());
        return codes.existsById(code.getId()) && codes.deleteAllOf(code.getTeacherId()) > 0;
    }

    private boolean mayHaveAnother(Long teacherId, Instant now) {
        codes.deleteOld(teacherId, now.minus(LIMIT_PERIOD));
        return codes.countByTeacherId(teacherId) < MAX_IN_PERIOD;
    }

    private Optional<Long> lockByEmail(String address) {
        return teachers.findByEmail(address)
                .map(Teacher::getId)
                .flatMap(teachers::lockById)
                .map(Teacher::getId);
    }
}
