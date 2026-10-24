package dev.jidnesh.arp.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 255) String email,
        // BCrypt ignores input past 72 bytes; cap it so that's never silent.
        @NotBlank @Size(min = 8, max = 72) String password
) {
}
