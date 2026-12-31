package gr.skam.tutor.service;

import gr.skam.tutor.dto.FormLink;
import gr.skam.tutor.exception.InvalidScheduleDataException;
import gr.skam.tutor.exception.ResourceNotFoundException;

/**
 * The one link a teacher sends to all students, which opens the form.
 *
 * <p>Every argument must be non-null; a {@code null} is a programming error and throws
 * {@link NullPointerException}.
 */
public interface FormLinkService {

    /**
     * Returns the teacher's link.
     *
     * @param teacherId the teacher
     * @return the link; without a token if the form was never opened
     */
    FormLink link(Long teacherId);

    /**
     * Opens or closes the form. The link stays the same, and is made the first time.
     *
     * @param teacherId the teacher
     * @param open whether students can fill it in from now on
     * @return the link
     * @throws ResourceNotFoundException if the teacher does not exist
     * @throws InvalidScheduleDataException if it would open without any region to choose from
     */
    FormLink accept(Long teacherId, boolean open);

    /**
     * Makes a new link, for when the old one reached people it should not. The old one stops
     * working at once; personal links of students keep working.
     *
     * @param teacherId the teacher
     * @return the new link, open or closed as before
     * @throws ResourceNotFoundException if the teacher does not exist
     */
    FormLink renew(Long teacherId);
}
