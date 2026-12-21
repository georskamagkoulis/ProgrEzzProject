package gr.skam.tutor.service;

import java.util.Objects;

import gr.skam.tutor.dto.FormLink;
import gr.skam.tutor.entity.StudentForm;
import gr.skam.tutor.repository.StudentFormRepository;
import gr.skam.tutor.repository.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class DefaultFormLinkService implements FormLinkService {

    private final TeacherRepository teachers;
    private final StudentFormRepository forms;
    private final Secrets secrets;
    private final FormEmails emails;

    DefaultFormLinkService(TeacherRepository teachers, StudentFormRepository forms,
            Secrets secrets, FormEmails emails) {
        this.teachers = teachers;
        this.forms = forms;
        this.secrets = secrets;
        this.emails = emails;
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
        form.accept(open);
        return view(form);
    }

    @Override
    public FormLink renew(Long teacherId) {
        StudentForm form = lockedForm(teacherId);
        form.renew(secrets.newToken());
        // Whoever paused the form with the old link has no new one; a personal link has its own
        // daily limit in FormEmails, which this does not reset.
        emails.forget(teacherId);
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
