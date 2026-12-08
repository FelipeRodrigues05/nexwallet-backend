package dev.labs.nexwallet.user.repository;

import dev.labs.nexwallet.user.model.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    // UserResponseDTO lists the user's accounts after the service transaction ends.
    @Override
    @EntityGraph(attributePaths = "accounts")
    Optional<User> findById(Long id);

    @EntityGraph(attributePaths = "accounts")
    Optional<User> findByEmail(String email);
    Optional<User> findByDocument(String document);
    boolean existsByEmail(String email);
    boolean existsByDocument(String document);
}
