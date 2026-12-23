package gr.skam.tutor.devdata;

import gr.skam.tutor.service.FormLinkService;
import gr.skam.tutor.service.ScheduleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Loads {@link DevData} when the application starts with the {@code dev} profile.
 *
 * <p>The dev profile runs only on an in-memory H2 database, or the application does not start.
 * An environment variable beats the profile's properties file, so with
 * {@code SPRING_DATASOURCE_URL} set (a real PostgreSQL, say) the dev profile would otherwise
 * write made-up students into a real database, and every teacher's sign-in code to the log
 * (see {@code LogLoginCodeSender}).
 *
 * <p>After loading, it builds the dev teacher's timetable with the real engine and writes it
 * to the log, to try the engine by hand, with the link of the teacher's student form. If the
 * data is not ready or the engine finds nothing, the exception stops the start, like data that
 * no longer fits the rules.
 */
@Component
@Profile("dev")
class DevDataRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DevDataRunner.class);

    private static final String IN_MEMORY_H2 = "jdbc:h2:mem:";

    private final DevData devData;
    private final ScheduleService schedules;
    private final FormLinkService links;

    DevDataRunner(DevData devData, ScheduleService schedules, FormLinkService links,
            @Value("${spring.datasource.url}") String datasourceUrl) {
        if (!isInMemory(datasourceUrl)) {
            // The URL itself is not told: it may carry a password.
            throw new IllegalStateException(
                    "The dev profile runs only on an in-memory H2 database");
        }
        this.devData = devData;
        this.schedules = schedules;
        this.links = links;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long teacherId = devData.load();
        LOG.info("Dev data loaded: teacher {} ({})", teacherId, DevData.TEACHER_EMAIL);
        LOG.info("Student form: /form#{}", links.accept(teacherId, true).token());
        TimetableText.lines(schedules.generate(teacherId).best()).forEach(LOG::info);
        LOG.info("Ready: the app can be used now");
    }

    // Visible for testing.
    static boolean isInMemory(String datasourceUrl) {
        return datasourceUrl.startsWith(IN_MEMORY_H2);
    }
}
