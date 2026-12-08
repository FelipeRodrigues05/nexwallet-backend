package com.spring.bank.common.config;

import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Keeps the legacy {@code domain} tree out of JPA.
 *
 * <p>{@code @ComponentScan} excludes {@code domain} from bean scanning, but Spring Data
 * and Hibernate scan on their own. Without this class the legacy repositories and
 * entities collide with the current ones ({@code BeanDefinitionOverrideException}) and
 * the application does not start in any runtime role.
 */
@Configuration
@EnableJpaRepositories(
        basePackages = "com.spring.bank",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.REGEX,
                pattern = "com\\.spring\\.bank\\.domain\\..*"
        )
)
@EntityScan(basePackages = {
        "com.spring.bank.account.model",
        "com.spring.bank.audit.model",
        "com.spring.bank.auth.model",
        "com.spring.bank.boleto.model",
        "com.spring.bank.card.model",
        "com.spring.bank.compliance.model",
        "com.spring.bank.investment.model",
        "com.spring.bank.limit.model",
        "com.spring.bank.loan.model",
        "com.spring.bank.openfinance.model",
        "com.spring.bank.pix.model",
        "com.spring.bank.savings.model",
        "com.spring.bank.scheduling.model",
        "com.spring.bank.transaction.model",
        "com.spring.bank.transfer.model",
        "com.spring.bank.twofa.model",
        "com.spring.bank.user.model"
})
public class JpaConfiguration {
}
