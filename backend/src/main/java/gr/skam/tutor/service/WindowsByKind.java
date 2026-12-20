package gr.skam.tutor.service;

import java.util.List;

import gr.skam.tutor.dto.WindowInput;
import gr.skam.tutor.entity.TeacherTimeWindow;
import gr.skam.tutor.entity.WeeklyInterval;
import gr.skam.tutor.entity.WindowKind;

/**
 * A teacher's stored windows, split by what they are for.
 *
 * @param windows every window, in week order, which each method keeps
 */
record WindowsByKind(List<TeacherTimeWindow> windows) {

    List<WeeklyInterval> intervals(WindowKind kind) {
        return windows.stream()
                .filter(window -> window.getKind() == kind)
                .map(TeacherTimeWindow::getInterval)
                .toList();
    }

    /** The same windows in the form the teacher submits them in. */
    List<WindowInput> inputs(WindowKind kind) {
        return intervals(kind).stream().map(WindowInput::of).toList();
    }
}
