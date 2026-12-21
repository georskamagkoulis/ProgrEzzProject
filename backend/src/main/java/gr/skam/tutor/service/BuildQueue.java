package gr.skam.tutor.service;

/**
 * Runs timetable builds away from the request that asked for them, so that the app gets an
 * answer at once and asks later how the build is going.
 *
 * <p>Its own type, not an {@link java.util.concurrent.Executor} bean: Spring Boot makes its
 * own pool of threads, which sends the sign-in emails, only while the application defines no
 * executor of its own. A build would then hold up the emails for a minute.
 */
interface BuildQueue {

    /**
     * Runs the build when its turn comes; returns at once.
     *
     * @param build the work; what it throws is logged and goes no further
     * @throws org.springframework.core.task.TaskRejectedException if the queue takes no more
     *         work, as while the server shuts down
     */
    void enqueue(Runnable build);
}
