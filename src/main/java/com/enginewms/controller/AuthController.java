package com.enginewms.controller;

import com.enginewms.config.ApiException;
import com.enginewms.dto.Dtos.*;
import com.enginewms.model.AppUser;
import com.enginewms.repo.UserRepository;
import com.enginewms.security.JwtService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        AppUser u = users.findByUsernameIgnoreCase(req.username().trim())
                .filter(AppUser::isActive)
                .filter(x -> encoder.matches(req.password(), x.getPassword()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Wrong username or password"));
        if (req.role() != null && !req.role().isBlank() && !u.getRole().name().equalsIgnoreCase(req.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This account is not a " + label(req.role()) + " account");
        }
        return new LoginResponse(jwt.generate(u.getUsername(), u.getRole().name()), u.getUsername(),
                u.getFullName(), u.getRole().name());
    }

    private String label(String role) {
        return switch (role.toUpperCase()) {
            case "FORKLIFTER" -> "fork lifter";
            case "SUPERVISOR" -> "supervisor";
            default -> role.toLowerCase();
        };
    }
}
