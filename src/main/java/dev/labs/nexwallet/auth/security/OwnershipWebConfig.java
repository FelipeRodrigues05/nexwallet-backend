package dev.labs.nexwallet.auth.security;

import dev.labs.nexwallet.account.repository.AccountRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class OwnershipWebConfig implements WebMvcConfigurer {

    private final OwnershipInterceptor ownershipInterceptor;

    // ObjectProvider: controller test slices load this configuration without repositories.
    public OwnershipWebConfig(ObjectProvider<AccountRepository> accounts) {
        this.ownershipInterceptor = new OwnershipInterceptor(new OwnershipGuard(accounts));
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(ownershipInterceptor);
    }
}
