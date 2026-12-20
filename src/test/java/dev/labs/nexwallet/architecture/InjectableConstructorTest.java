package dev.labs.nexwallet.architecture;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every Spring component can be created by Spring. A class with several constructors (say,
 * one taking a test clock) and none marked {@code @Autowired} makes Spring look for a
 * no-argument constructor and the application fails at startup, while unit tests, which
 * call a constructor directly, still pass. This happened to ComplianceReleaseService.
 */
class InjectableConstructorTest {

    @Test
    void everyComponentHasOneConstructorSpringCanChoose() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class)); // @Service, @Controller... too

        List<String> scanned = new ArrayList<>();
        List<String> ambiguous = new ArrayList<>();
        for (BeanDefinition candidate : scanner.findCandidateComponents("dev.labs.nexwallet")) {
            Class<?> type = Class.forName(candidate.getBeanClassName());
            scanned.add(type.getName());
            Constructor<?>[] constructors = type.getDeclaredConstructors();
            if (constructors.length < 2) continue;
            long autowired = Arrays.stream(constructors).filter(c -> c.isAnnotationPresent(Autowired.class)).count();
            boolean noArgs = Arrays.stream(constructors).anyMatch(c -> c.getParameterCount() == 0);
            if (autowired != 1 && !noArgs) {
                ambiguous.add(type.getName() + " has " + constructors.length + " constructors and " + autowired + " marked @Autowired");
            }
        }

        assertThat(scanned).as("components found on the classpath").hasSizeGreaterThan(50);
        assertThat(ambiguous).as("components Spring cannot instantiate").isEmpty();
    }
}
