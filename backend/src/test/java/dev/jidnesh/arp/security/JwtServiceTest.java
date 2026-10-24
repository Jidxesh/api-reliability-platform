package dev.jidnesh.arp.security;

import dev.jidnesh.arp.support.TestProps;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-24T12:00:00Z");
    private final JwtService jwt = new JwtService(TestProps.defaults(), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void roundTrips() {
        UUID id = UUID.randomUUID();
        var user = jwt.verify(jwt.issue(id, "ada@example.com"));
        assertThat(user).contains(new AuthenticatedUser(id, "ada@example.com"));
    }

    @Test
    void rejectsExpired() {
        String token = jwt.issue(UUID.randomUUID(), "a@b.c");
        var later = new JwtService(TestProps.defaults(), Clock.fixed(NOW.plusSeconds(7200), ZoneOffset.UTC));
        assertThat(later.verify(token)).isEmpty();
    }

    @Test
    void rejectsTamperedAndForeignTokens() {
        String token = jwt.issue(UUID.randomUUID(), "a@b.c");
        assertThat(jwt.verify(token.substring(0, token.length() - 2) + "xx")).isEmpty();
        assertThat(jwt.verify("not.a.jwt")).isEmpty();

        var other = new JwtService(new dev.jidnesh.arp.config.ArpProperties("all",
                new dev.jidnesh.arp.config.ArpProperties.Jwt("another-secret-another-secret-0123456",
                        java.time.Duration.ofHours(1)),
                TestProps.defaults().monitoring(), TestProps.defaults().incidents(), TestProps.defaults().alerts(), TestProps.defaults().retention(),
                TestProps.defaults().corsAllowedOrigins()), Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(jwt.verify(other.issue(UUID.randomUUID(), "a@b.c"))).isEmpty();
    }
}
