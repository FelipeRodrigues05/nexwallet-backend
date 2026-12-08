package dev.labs.nexwallet.domain.repository;

import dev.labs.nexwallet.domain.model.Client;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ClientRepository extends JpaRepository<Client, String> {
    Optional<Client> findByClientId(String clientId);
    boolean existsByClientId(String clientId);
}
