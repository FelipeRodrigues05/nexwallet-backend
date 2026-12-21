package dev.labs.nexwallet.user.controller;

import dev.labs.nexwallet.user.dto.CreateUserDTO;
import dev.labs.nexwallet.user.dto.UpdateUserDTO;
import dev.labs.nexwallet.user.dto.UserResponseDTO;
import dev.labs.nexwallet.user.model.User;
import dev.labs.nexwallet.user.service.CreateUserService;
import dev.labs.nexwallet.user.service.FindUserService;
import dev.labs.nexwallet.user.service.UpdateUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {

    private final CreateUserService createUserService;
    private final FindUserService findUserService;
    private final UpdateUserService updateUserService;

    @PostMapping
    public ResponseEntity<UserResponseDTO> createUser(@Valid @RequestBody CreateUserDTO body) {
        User user = createUserService.create(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(new UserResponseDTO(user));
    }

    @GetMapping
    public ResponseEntity<UserResponseDTO> getUser(@RequestParam Long userId) {
        User user = findUserService.getById(userId);
        return ResponseEntity.ok(new UserResponseDTO(user));
    }

    // Named userId: OwnershipGuard lets a user update only themselves.
    @PutMapping("/update/{userId}")
    public ResponseEntity<UserResponseDTO> updateUser(@Valid @RequestBody UpdateUserDTO body, @PathVariable Long userId) {
        User user = updateUserService.update(userId, body);
        return ResponseEntity.ok(new UserResponseDTO(user));
    }
}
