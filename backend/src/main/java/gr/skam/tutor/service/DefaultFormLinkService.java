package gr.skam.tutor.service;

import java.util.Objects;

import gr.skam.tutor.dto.FormLink;
import gr.skam.tutor.entity.StudentForm;
import gr.skam.tutor.exception.ProblemCode;
import gr.skam.tutor.repository.StudentFormRepository;
import gr.skam.tutor.repository.TeacherRegionRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultFormLinkService implements FormLinkService {

    private final TeacherRepository teachers;
    private final StudentFormRepository forms;
    private final TeacherRegionRepository regions;
    private final Secrets secrets;

    DefaultFormLinkService(TeacherRepository teachers, StudentFormRepository forms,
            TeacherRegionRepository regions, Secrets secrets) {
        this.teachers = teachers;
        this.forms = forms;
        this.regions = regions;
        this.secrets = secrets;
    }

    @Override
    @Transactional(readOnly = true)
    public FormLink link(Long teacherId) {
        Objects.requireNonNull(teacherId, "teacherId");
        return forms.findById(teacherId)
                .map(DefaultFormLinkService::view)
                .orElseGet(() -> new FormLink(null, false));
    }

    @Override
    public FormLink accept(Long teacherId, boolean open) {
        StudentForm form = lockedForm(teacherId);
        if (open && !regions.existsByTeacherId(teacherId)) {
            // No student could fill it in: the region is required.
            Problems problems = new Problems();
            problems.add("regions", ProblemCode.REQUIRED);
            problems.throwIfAny();
        }
        form.accept(open);
        return view(form);
    }

    @Override
    public FormLink renew(Long teacherId) {
        StudentForm form = lockedForm(teacherId);
        form.renew(secrets.newToken());
        return view(form);
    }

    /** The lock makes an answer sent at the same moment finish first, or find the form closed. */
    private StudentForm lockedForm(Long teacherId) {
        Teachers.lock(teachers, teacherId);
        return forms.findById(teacherId)
                .orElseGet(() -> forms.save(new StudentForm(teacherId, secrets.newToken())));
    }

    private static FormLink view(StudentForm form) {
        return new FormLink(form.getToken(), form.isOpen());
    }
}
