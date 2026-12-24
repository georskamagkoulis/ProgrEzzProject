package gr.skam.tutor.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/** Where students reach the application from the internet, for the links in their emails. */
@Component
class PublicUrl {

    private final String base;

    /**
     * Checks the address of the environment.
     *
     * @param url such as {@code https://example.gr}, with or without a slash at the end
     * @throws IllegalStateException if it is not {@code https}: a personal link opens a student's
     *         data and must not travel unencrypted; only the dev profile may use this computer
     */
    PublicUrl(@Value("${tutor.public-url}") String url, Environment environment) {
        boolean isLocal = url.startsWith("http://localhost:")
                && environment.acceptsProfiles(Profiles.of("dev"));
        if (!url.startsWith("https://") && !isLocal) {
            throw new IllegalStateException("TUTOR_PUBLIC_URL must start with https://");
        }
        this.base = url.replaceAll("/+$", "");
    }

    /** The secret goes after the {@code #}, a part browsers never send to a server. */
    String personalLink(String token) {
        return base + "/answer#" + token;
    }
}
