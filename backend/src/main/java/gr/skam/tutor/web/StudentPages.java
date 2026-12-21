package gr.skam.tutor.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * The addresses of the student form. Both show the same page, which reads the link's secret
 * from after the {@code #}, a part browsers never send. A personal secret then travels only in
 * a header, so no server logs it; see {@link StudentFormController}.
 */
@Configuration(proxyBeanMethods = false)
class StudentPages implements WebMvcConfigurer {

    private static final String PAGE = "forward:/student-form/index.html";

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/form").setViewName(PAGE);
        registry.addViewController("/answer").setViewName(PAGE);
    }
}
