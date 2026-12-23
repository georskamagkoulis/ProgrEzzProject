package gr.skam.tutor;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.scheduling.config.ScheduledTaskHolder;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The sender of students' emails is on Spring's schedule. Without it no email would ever leave,
 * and nothing would fail. Set up like {@link HealthEndpointTest}, to share its context.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OutboxScheduleTest {

    private final ScheduledTaskHolder schedule;

    OutboxScheduleTest(ScheduledTaskHolder schedule) {
        this.schedule = schedule;
    }

    @Test
    void theSenderRunsBySchedule() {
        assertThat(schedule.getScheduledTasks())
                .extracting(Object::toString)
                .anyMatch(task -> task.contains("OutboxSender.sendDue"));
    }
}
