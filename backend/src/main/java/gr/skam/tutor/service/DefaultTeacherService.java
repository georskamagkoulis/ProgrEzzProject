package gr.skam.tutor.service;

import java.time.Clock;
import java.time.Instant;

import gr.skam.tutor.dto.TeacherInput;
import gr.skam.tutor.dto.TeacherProfile;
import gr.skam.tutor.entity.Emails;
import gr.skam.tutor.entity.Teacher;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.TeacherRepository;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultTeacherService implements TeacherService {

    private final TeacherRepository teachers;
    private final Validator validator;
    private final Clock clock;

    DefaultTeacherService(TeacherRepository teachers, Validator validator, Clock clock) {
        this.teachers = teachers;
        this.validator = validator;
        this.clock = clock;
    }

    @Override
    public Long register(TeacherInput input) {
        Problems problems = new Problems();
        problems.validate(validator, input);
        if (input.email() != null && teachers.existsByEmail(Emails.normalize(input.email()))) {
            problems.add("email", ProblemCode.DUPLICATE);
        }
        problems.throwIfAny();

        Teacher teacher = new Teacher(input.displayName(), input.email(),
                Instant.now(clock));
        return teachers.save(teacher).getId();
    }

    @Override
    @Transactional(readOnly = true)
    public TeacherProfile profile(Long teacherId) {
        Teacher teacher = Teachers.require(teachers, teacherId);
        return new TeacherProfile(teacher.getDisplayName(), teacher.getEmail());
    }
}
