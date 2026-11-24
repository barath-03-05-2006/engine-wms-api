package com.enginewms.controller;

import com.enginewms.config.ApiException;
import com.enginewms.dto.Dtos.*;
import com.enginewms.model.AppUser;
import com.enginewms.repo.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class UserController {
    private final UserRepository users;
    private final PasswordEncoder encoder;

    private UserView view(AppUser u) {
        return new UserView(u.getId(), u.getUsername(), u.getFullName(), u.getRole().name(), u.isActive());
    }

    @GetMapping
    public List<UserView> list() { return users.findAll().stream().map(this::view).toList(); }

    @PostMapping
    public UserView create(@Valid @RequestBody CreateUserRequest req) {
        if (users.existsByUsernameIgnoreCase(req.username().trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }
        AppUser u = new AppUser();
        u.setUsername(req.username().trim());
        u.setPassword(encoder.encode(req.password()));
        u.setFullName(req.fullName());
        u.setRole(req.role());
        return view(users.save(u));
    }

    @PutMapping("/{id}/active")
    public UserView setActive(@PathVariable Long id, @RequestParam boolean value) {
        AppUser u = users.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        u.setActive(value);
        return view(users.save(u));
    }
}
