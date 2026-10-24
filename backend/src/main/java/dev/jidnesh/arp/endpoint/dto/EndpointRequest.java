package dev.jidnesh.arp.endpoint.dto;

import dev.jidnesh.arp.endpoint.CheckMethod;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body for both create and full update. */
public record EndpointRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 2048) String url,
        @NotNull CheckMethod httpMethod,
        @NotNull @Min(30) @Max(86400) Integer intervalSeconds,
        @NotNull @Min(100) @Max(30000) Integer timeoutMs,
        @NotNull @Min(100) @Max(599) Integer expectedStatus,
        Boolean active
) {
}
