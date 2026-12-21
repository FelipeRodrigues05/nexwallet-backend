package dev.labs.nexwallet.architecture;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * OwnershipGuard recognises accounts and users by the name of the path variable. A route
 * such as /transaction/account/{id} would not be checked (and is closed to customers), so
 * every /account/{...} and /user/{...} segment must be named accountId or userId.
 */
class OwnedPathVariableTest {

    private static final Pattern OWNED_SEGMENT = Pattern.compile("/(account|user)/\\{(\\w+)}");

    @Test
    void accountAndUserPathVariablesAreNamedSoTheirOwnerIsChecked() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

        List<String> routes = new ArrayList<>();
        List<String> misnamed = new ArrayList<>();
        for (BeanDefinition candidate : scanner.findCandidateComponents("dev.labs.nexwallet")) {
            Class<?> type = Class.forName(candidate.getBeanClassName());
            RequestMapping base = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
            String[] prefixes = base == null || base.path().length == 0 ? new String[] {""} : base.path();
            for (Method method : type.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) continue;
                String[] paths = mapping.path().length == 0 ? new String[] {""} : mapping.path();
                for (String prefix : prefixes) {
                    for (String path : paths) {
                        String route = prefix + path;
                        routes.add(route);
                        Matcher m = OWNED_SEGMENT.matcher(route);
                        while (m.find()) {
                            String expected = m.group(1) + "Id";
                            // {number} is an account number, not an id: closed to customers on purpose.
                            if (!m.group(2).equals(expected) && !m.group(2).equals("number")) {
                                misnamed.add(type.getSimpleName() + " " + route + " (expected {" + expected + "})");
                            }
                        }
                    }
                }
            }
        }

        assertThat(routes).as("routes found").hasSizeGreaterThan(50);
        assertThat(misnamed).isEmpty();
    }
}
