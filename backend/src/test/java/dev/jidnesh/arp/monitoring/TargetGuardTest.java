package dev.jidnesh.arp.monitoring;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TargetGuardTest {

    private static TargetGuard resolvingTo(String ip) {
        return new TargetGuard(false, host -> new InetAddress[]{InetAddress.getByName(ip)});
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "127.0.0.1", "10.1.2.3", "172.16.0.1", "172.31.255.255", "192.168.1.1", "169.254.169.254",
            "100.64.0.1", "0.0.0.0", "224.0.0.1", "255.255.255.255", "198.18.0.1",
            "::1", "::", "fe80::1", "fd00:ec2::254", "fc00::1", "::ffff:127.0.0.1", "::ffff:10.0.0.1",
            "64:ff9b::a9fe:a9fe", "2001:db8::1"
    })
    void blocksPrivateAndReservedAddresses(String ip) throws Exception {
        assertThat(TargetGuard.isBlocked(InetAddress.getByName(ip))).as(ip).isTrue();
        assertThatThrownBy(() -> resolvingTo(ip).validateForRegistration("https://evil.example/"))
                .isInstanceOf(InvalidTargetException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"93.184.216.34", "8.8.8.8", "172.32.0.1", "100.128.0.1", "2606:4700::1111"})
    void allowsPublicAddresses(String ip) throws Exception {
        assertThat(TargetGuard.isBlocked(InetAddress.getByName(ip))).as(ip).isFalse();
    }

    @Test
    void rejectsIfAnyResolvedAddressIsPrivate() {
        var guard = new TargetGuard(false, host -> new InetAddress[]{
                InetAddress.getByName("8.8.8.8"), InetAddress.getByName("10.0.0.1")});
        assertThatThrownBy(() -> guard.validateForRegistration("https://mixed.example/"))
                .isInstanceOf(InvalidTargetException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://example.com", "file:///etc/passwd", "gopher://x", "example.com/path",
            "https://user:pass@example.com/", "https://example.com/#frag", "http:///nohost", "not a url"})
    void rejectsMalformedOrDisallowedUrls(String url) {
        assertThatThrownBy(() -> resolvingTo("8.8.8.8").validateForRegistration(url))
                .isInstanceOf(InvalidTargetException.class);
    }

    @Test
    void rejectsUnresolvableHost() {
        var guard = new TargetGuard(false, host -> {
            throw new UnknownHostException(host);
        });
        assertThatThrownBy(() -> guard.validateForRegistration("https://nope.invalid/"))
                .hasMessageContaining("resolved");
    }

    @Test
    void normalisesValidUrl() {
        URI uri = resolvingTo("8.8.8.8").validateForRegistration("  https://api.example.com/a/../b?x=1 ");
        assertThat(uri).hasToString("https://api.example.com/b?x=1");
    }

    @Test
    void allowPrivateSkipsResolution() {
        var guard = new TargetGuard(true, host -> {
            throw new AssertionError("should not resolve");
        });
        assertThat(guard.validateForRegistration("http://localhost:8080/health").getHost()).isEqualTo("localhost");
    }
}
