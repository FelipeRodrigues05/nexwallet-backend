package dev.labs.nexwallet.common.config;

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
        basePackages = "dev.labs.nexwallet",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.REGEX,
                pattern = "dev\\.labs\\.nexwallet\\.domain\\..*"
        )
)
@EntityScan(basePackages = {
        "dev.labs.nexwallet.account.model",
        "dev.labs.nexwallet.audit.model",
        "dev.labs.nexwallet.auth.model",
        "dev.labs.nexwallet.boleto.model",
        "dev.labs.nexwallet.card.model",
        "dev.labs.nexwallet.compliance.model",
        "dev.labs.nexwallet.investment.model",
        "dev.labs.nexwallet.limit.model",
        "dev.labs.nexwallet.loan.model",
        "dev.labs.nexwallet.openfinance.model",
        "dev.labs.nexwallet.pix.model",
        "dev.labs.nexwallet.savings.model",
        "dev.labs.nexwallet.scheduling.model",
        "dev.labs.nexwallet.transaction.model",
        "dev.labs.nexwallet.transfer.model",
        "dev.labs.nexwallet.twofa.model",
        "dev.labs.nexwallet.user.model"
})
public class JpaConfiguration {
}
