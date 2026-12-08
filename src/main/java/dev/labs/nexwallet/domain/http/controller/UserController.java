package dev.labs.nexwallet.domain.http.controller;

import dev.labs.nexwallet.domain.dto.user.CreateUserDTO;
import dev.labs.nexwallet.domain.dto.user.UpdateUserDTO;
import dev.labs.nexwallet.domain.dto.user.UserResponseDTO;
import dev.labs.nexwallet.domain.model.User;
import dev.labs.nexwallet.domain.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @PostMapping
    public ResponseEntity<UserResponseDTO> createUser(@Valid @RequestBody CreateUserDTO body) {
        User user = this.userService.create(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(new UserResponseDTO(user));
    }

    @PutMapping("/update/{id}")
    public ResponseEntity<UserResponseDTO> updateUser(@Valid @RequestBody UpdateUserDTO body, @PathVariable Long id) {
        User user = this.userService.update(id, body);
        return ResponseEntity.ok(new UserResponseDTO(user));
    }
}
