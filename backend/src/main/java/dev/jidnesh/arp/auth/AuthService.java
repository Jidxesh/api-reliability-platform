package dev.jidnesh.arp.auth;

import dev.jidnesh.arp.auth.dto.AuthResponse;
import dev.jidnesh.arp.auth.dto.LoginRequest;
import dev.jidnesh.arp.auth.dto.RegisterRequest;
import dev.jidnesh.arp.exception.ConflictException;
import dev.jidnesh.arp.exception.NotFoundException;
import dev.jidnesh.arp.security.JwtService;
import dev.jidnesh.arp.user.User;
import dev.jidnesh.arp.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

@Service
public class AuthService {

    // Compared against when the email is unknown so both paths cost one BCrypt check.
    private final String dummyHash;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        User user;
        try {
            user = users.saveAndFlush(new User(req.name().trim(), email, passwordEncoder.encode(req.password()),
                    clock.instant()));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("An account with this email already exists");
        }
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        var user = users.findByEmailIgnoreCase(req.email().trim());
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(req.password(), hash);
        if (user.isEmpty() || !matches) {
            throw new BadCredentialsException("Invalid email or password");
        }
        return toResponse(user.get());
    }

    @Transactional(readOnly = true)
    public AuthResponse.UserInfo me(UUID userId) {
        return users.findById(userId)
                .map(u -> new AuthResponse.UserInfo(u.getId(), u.getName(), u.getEmail()))
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private AuthResponse toResponse(User user) {
        String token = jwtService.issue(user.getId(), user.getEmail());
        return new AuthResponse(token, jwtService.ttl().toSeconds(),
                new AuthResponse.UserInfo(user.getId(), user.getName(), user.getEmail()));
    }
}
