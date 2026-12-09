package dev.labs.nexwallet.auth.config;

import dev.labs.nexwallet.auth.dto.CreateClientDTO;
import dev.labs.nexwallet.auth.model.Client;
import dev.labs.nexwallet.auth.repository.ClientRepository;
import dev.labs.nexwallet.auth.service.CreateClientService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@ConditionalOnProperty(name = "nexwallet.runtime.role", havingValue = "api", matchIfMissing = true)
@RequiredArgsConstructor
public class ClientSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ClientSeeder.class);

    private final CreateClientService createClientService;
    private final ClientRepository clientRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.client.default.id:nexwallet-app}")
    private String defaultClientId;

    @Value("${app.client.default.name:NexWallet App}")
    private String defaultClientName;

    @Value("${app.client.default.secret:}")
    private String defaultClientSecret;

    @Override
    public void run(ApplicationArguments args) {
        boolean hasFixedSecret = !defaultClientSecret.isBlank();
        Optional<Client> existing = clientRepository.findByClientId(defaultClientId);

        if (existing.isEmpty()) {
            var created = createClientService.create(
                    new CreateClientDTO(defaultClientId, defaultClientName),
                    hasFixedSecret ? defaultClientSecret : null
            );
            if (hasFixedSecret) {
                log.info("Default client seeded: clientId={}", created.clientId());
            } else {
                // A generated secret is shown once, because there is no other way to read it back.
                log.warn("Default client seeded with a generated secret: clientId={} secret={} "
                        + "(set DEFAULT_CLIENT_SECRET to choose one and keep it out of the logs)",
                        created.clientId(), created.clientSecret());
            }
        } else if (hasFixedSecret) {
            Client client = existing.get();
            client.setClientSecret(passwordEncoder.encode(defaultClientSecret));
            clientRepository.save(client);
            log.info("Default client secret updated: clientId={}", defaultClientId);
        }
    }
}
