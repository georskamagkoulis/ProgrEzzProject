package gr.skam.tutor.service;

import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.support.TaskUtils;
import org.springframework.stereotype.Component;

/**
 * Runs builds on a few threads of their own, one per build, in the order they came; the rest
 * wait. One at a time by default (decision of 22/12/2026): the solver already uses every core,
 * so two builds at once would each take twice as long and finish no sooner.
 *
 * <p>Nothing limits how many wait: each teacher has at most one build waiting or running (see
 * {@link DefaultTimetableBuilds}), and only teachers added by hand can sign in.
 */
@Component
class ThreadBuildQueue implements BuildQueue {

    private final ThreadPoolTaskExecutor threads = new ThreadPoolTaskExecutor();

    /**
     * Starts the threads.
     *
     * @param atOnce how many builds run at the same time; property
     *               {@code tutor.builds.at-once}, 1 if not set
     */
    ThreadBuildQueue(@Value("${tutor.builds.at-once:1}") int atOnce) {
        if (atOnce < 1) {
            throw new IllegalArgumentException("tutor.builds.at-once must be at least 1");
        }
        threads.setCorePoolSize(atOnce);
        threads.setMaxPoolSize(atOnce);
        threads.setThreadNamePrefix("timetable-build-");
        // The solver cannot be stopped halfway: on shutdown its threads must not keep the
        // application alive. The teacher builds again; what was saved before stays a draft.
        threads.setDaemon(true);
        threads.initialize();
    }

    @Override
    public void enqueue(Runnable build) {
        threads.execute(TaskUtils.decorateTaskWithErrorHandler(build,
                TaskUtils.LOG_AND_SUPPRESS_ERROR_HANDLER, false));
    }

    /** Lets go of the threads when the application stops; a running build is abandoned. */
    @PreDestroy
    void stop() {
        threads.shutdown();
    }
}
