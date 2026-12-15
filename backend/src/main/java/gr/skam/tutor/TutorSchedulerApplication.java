package gr.skam.tutor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the tutor-scheduler REST API.
 *
 * <p>Component scanning starts from this package, so every bean must live in
 * {@code gr.skam.tutor} or one of its sub-packages. The scheduling engine in
 * {@code gr.skam.tutor.engine} deliberately contains no beans: it is plain Java that the
 * services call. The class is not {@code final} because {@code @SpringBootApplication} is
 * also a {@code @Configuration} class, which Spring subclasses with CGLIB.
 */
@SpringBootApplication
public class TutorSchedulerApplication {

    /**
     * Starts the embedded web server and the Spring application context.
     *
     * @param args command-line arguments, passed on to Spring for property overrides
     *             such as {@code --server.port=9090}
     */
    public static void main(String[] args) {
        SpringApplication.run(TutorSchedulerApplication.class, args);
    }
}
