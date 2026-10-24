package dev.jidnesh.arp.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

@Validated
@ConfigurationProperties(prefix = "arp")
public record ArpProperties(
        @NotBlank String role,
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Monitoring monitoring,
        @Valid @NotNull Incidents incidents,
        @Valid @NotNull Alerts alerts,
        @Valid @NotNull Retention retention,
        @NotNull List<String> corsAllowedOrigins
) {

    public record Retention(
            /* Raw check results older than this are purged. Keep above the longest metrics window (30 days). */
            @Min(1) @DefaultValue("35") int resultsDays,
            @NotNull @DefaultValue("15m") Duration interval
    ) {
    }

    public record Jwt(
            @NotBlank @Size(min = 32, message = "must be at least 32 characters (256 bits)") String secret,
            @NotNull @DefaultValue("12h") Duration ttl
    ) {
    }

    public record Monitoring(
            @NotNull @DefaultValue("2s") Duration pollInterval,
            @Min(1) @DefaultValue("50") int batchSize,
            @Min(1) @DefaultValue("100") int maxConcurrency,
            /* Lets checks reach localhost/private ranges. Only for local testing. */
            @DefaultValue("false") boolean allowPrivateTargets
    ) {
    }

    public record Incidents(
            /* Consecutive failed checks required before an incident opens. */
            @Min(1) @DefaultValue("2") int failureThreshold
    ) {
    }

    public record Alerts(
            @DefaultValue("alerts@arp.local") String emailFrom
    ) {
    }
}
