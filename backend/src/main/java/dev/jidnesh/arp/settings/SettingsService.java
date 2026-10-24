package dev.jidnesh.arp.settings;

import dev.jidnesh.arp.alert.WebhookNotifier;
import dev.jidnesh.arp.exception.BadRequestException;
import dev.jidnesh.arp.exception.NotFoundException;
import dev.jidnesh.arp.monitoring.InvalidTargetException;
import dev.jidnesh.arp.monitoring.TargetGuard;
import dev.jidnesh.arp.user.User;
import dev.jidnesh.arp.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class SettingsService {

    private final UserRepository users;
    private final TargetGuard guard;
    private final WebhookNotifier webhooks;

    public SettingsService(UserRepository users, TargetGuard guard, WebhookNotifier webhooks) {
        this.users = users;
        this.guard = guard;
        this.webhooks = webhooks;
    }

    @Transactional(readOnly = true)
    public SettingsResponse get(UUID userId) {
        return new SettingsResponse(user(userId).getWebhookUrl());
    }

    @Transactional
    public SettingsResponse update(UUID userId, SettingsRequest req) {
        User user = user(userId);
        String url = req.webhookUrl() == null || req.webhookUrl().isBlank()
                ? null
                : guard.validateForRegistration(req.webhookUrl()).toString();
        user.setWebhookUrl(url);
        return new SettingsResponse(url);
    }

    /** Sends a test message to the saved webhook; failures surface as a 400 with the reason. */
    @Transactional(readOnly = true)
    public void testWebhook(UUID userId) {
        String url = user(userId).getWebhookUrl();
        if (url == null) {
            throw new BadRequestException("No webhook configured");
        }
        try {
            webhooks.sendTest(url);
        } catch (InvalidTargetException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BadRequestException("Webhook test interrupted");
        } catch (Exception e) {
            throw new BadRequestException("Webhook test failed: " + e.getMessage());
        }
    }

    private User user(UUID id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
    }
}
