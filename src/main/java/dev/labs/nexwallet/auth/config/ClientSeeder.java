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

    // The compliance back office: the compliance-engine lets this client (and only
    // allow-listed clients) decide held transactions and AML flags. Seeding it keeps the
    // id from being registered by anyone else through the public /clients endpoint.
    @Value("${app.client.backoffice.id:nexwallet-backoffice}")
    private String backofficeClientId;

    @Value("${app.client.backoffice.name:NexWallet Compliance Back Office}")
    private String backofficeClientName;

    @Value("${app.client.backoffice.secret:}")
    private String backofficeClientSecret;

    @Override
    public void run(ApplicationArguments args) {
        seed(defaultClientId, defaultClientName, defaultClientSecret, "DEFAULT_CLIENT_SECRET");
        if (!backofficeClientId.isBlank()) {
            seed(backofficeClientId, backofficeClientName, backofficeClientSecret, "BACKOFFICE_CLIENT_SECRET");
        }
    }

    private void seed(String clientId, String name, String secret, String secretVariable) {
        boolean hasFixedSecret = !secret.isBlank();
        Optional<Client> existing = clientRepository.findByClientId(clientId);

        if (existing.isEmpty()) {
            var created = createClientService.create(new CreateClientDTO(clientId, name), hasFixedSecret ? secret : null);
            if (hasFixedSecret) {
                log.info("Client seeded: clientId={}", created.clientId());
            } else {
                // A generated secret is shown once, because there is no other way to read it back.
                log.warn("Client seeded with a generated secret: clientId={} secret={} "
                        + "(set {} to choose one and keep it out of the logs)",
                        created.clientId(), created.clientSecret(), secretVariable);
            }
        } else if (hasFixedSecret) {
            Client client = existing.get();
            client.setClientSecret(passwordEncoder.encode(secret));
            clientRepository.save(client);
            log.info("Client secret updated: clientId={}", clientId);
        }
    }
}
