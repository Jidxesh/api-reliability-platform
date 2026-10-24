package dev.jidnesh.arp.settings;

import dev.jidnesh.arp.config.ConditionalOnRole;
import dev.jidnesh.arp.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
@ConditionalOnRole(ConditionalOnRole.API)
public class SettingsController {

    private final SettingsService settings;

    public SettingsController(SettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    public SettingsResponse get(@AuthenticationPrincipal AuthenticatedUser user) {
        return settings.get(user.id());
    }

    @PutMapping
    public SettingsResponse update(@AuthenticationPrincipal AuthenticatedUser user,
                                   @Valid @RequestBody SettingsRequest req) {
        return settings.update(user.id(), req);
    }

    @PostMapping("/webhook/test")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void testWebhook(@AuthenticationPrincipal AuthenticatedUser user) {
        settings.testWebhook(user.id());
    }
}
