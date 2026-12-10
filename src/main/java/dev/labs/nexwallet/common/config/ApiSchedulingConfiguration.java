package dev.labs.nexwallet.common.config;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;

/**
 * Keeps scheduled domain jobs in the API process while the first worker
 * services share the application binary. Without this boundary every worker
 * instance would execute every scheduled banking job.
 *
 * <p>Several api replicas (Kubernetes) would still each run every job, so each job also
 * takes a ShedLock row in the {@code shedlock} table: one replica runs it, the others
 * skip that run. lockAtLeastFor keeps a replica whose clock is a little behind from
 * running the same job again right after another finished it; the lock uses the
 * database clock, not the pods'.
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT1H", defaultLockAtLeastFor = "PT5M")
@ConditionalOnProperty(name = "nexwallet.runtime.role", havingValue = "api", matchIfMissing = true)
public class ApiSchedulingConfiguration {

    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }
}
