package dev.jidnesh.arp.auth;

import dev.jidnesh.arp.auth.dto.AuthResponse;
import dev.jidnesh.arp.auth.dto.LoginRequest;
import dev.jidnesh.arp.auth.dto.RegisterRequest;
import dev.jidnesh.arp.config.ConditionalOnRole;
import dev.jidnesh.arp.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@ConditionalOnRole(ConditionalOnRole.API)
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }

    @GetMapping("/me")
    public AuthResponse.UserInfo me(@AuthenticationPrincipal AuthenticatedUser user) {
        return authService.me(user.id());
    }
}
