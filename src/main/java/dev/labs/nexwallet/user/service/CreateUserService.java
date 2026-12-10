package dev.labs.nexwallet.user.service;

import dev.labs.nexwallet.common.exception.EmailAlreadyExistsException;
import dev.labs.nexwallet.user.dto.CreateUserDTO;
import dev.labs.nexwallet.user.enums.UserType;
import dev.labs.nexwallet.user.messaging.UserEventPublisher;
import dev.labs.nexwallet.user.model.User;
import dev.labs.nexwallet.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreateUserService {

    private static final Logger log = LoggerFactory.getLogger(CreateUserService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserEventPublisher userEventPublisher;

    @Transactional
    public User create(CreateUserDTO data) {
        if (userRepository.existsByEmail(data.email())) {
            throw new EmailAlreadyExistsException("User with this EMAIL already exists");
        }

        String digits = data.document().replaceAll("\\D", "");

        User user = new User();
        user.setName(data.name());
        user.setEmail(data.email().trim().toLowerCase());
        user.setDocument(data.document());
        user.setPassword(passwordEncoder.encode(data.password()));
        user.setType(digits.length() == 14 ? UserType.COMPANY : UserType.INDIVIDUAL);

        User saved = userRepository.saveAndFlush(user);
        userEventPublisher.created(saved);
        log.info("User created: id={} email={} type={}", saved.getId(), saved.getEmail(), saved.getType());
        return saved;
    }
}
