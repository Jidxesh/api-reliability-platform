package dev.jidnesh.arp.auth.dto;

import java.util.UUID;

public record AuthResponse(String token, long expiresInSeconds, UserInfo user) {

    public record UserInfo(UUID id, String name, String email) {
    }
}
