package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.config.ArpProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * SSRF guard for monitored URLs. Only http(s) is allowed, and every address the host resolves to
 * must be publicly routable: no loopback, private, link-local (cloud metadata), CGNAT, multicast,
 * or reserved ranges.
 * <p>
 * Checks run at registration and again before every request, which limits DNS-rebinding exposure
 * to the gap between this lookup and the HTTP client's own lookup. Redirects are never followed.
 */
@Component
public class TargetGuard {

    @FunctionalInterface
    public interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private final boolean allowPrivate;
    private final Resolver resolver;

    @Autowired
    public TargetGuard(ArpProperties props) {
        this(props.monitoring().allowPrivateTargets(), InetAddress::getAllByName);
    }

    /** For tests and tools that need a custom resolver. */
    public TargetGuard(boolean allowPrivate, Resolver resolver) {
        this.allowPrivate = allowPrivate;
        this.resolver = resolver;
    }

    /** Parses, normalises and validates a user-supplied URL. */
    public URI validateForRegistration(String raw) {
        URI uri = parse(raw);
        checkResolvable(uri);
        return uri;
    }

    /** Re-validates a stored URL immediately before a check. */
    public void checkBeforeRequest(URI uri) {
        checkResolvable(uri);
    }

    static URI parse(String raw) {
        URI uri;
        try {
            uri = new URI(raw.trim()).normalize();
        } catch (URISyntaxException e) {
            throw new InvalidTargetException("URL is not valid");
        }
        String scheme = uri.getScheme() == null ? null : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new InvalidTargetException("URL must use http or https");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new InvalidTargetException("URL must include a host");
        }
        if (uri.getRawUserInfo() != null) {
            throw new InvalidTargetException("URL must not contain credentials");
        }
        if (uri.getRawFragment() != null) {
            throw new InvalidTargetException("URL must not contain a fragment");
        }
        return uri;
    }

    private void checkResolvable(URI uri) {
        if (allowPrivate) {
            return;
        }
        String host = uri.getHost();
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        InetAddress[] addresses;
        try {
            addresses = resolver.resolve(host);
        } catch (UnknownHostException e) {
            throw new InvalidTargetException("Host could not be resolved");
        }
        if (addresses.length == 0) {
            throw new InvalidTargetException("Host could not be resolved");
        }
        for (InetAddress address : addresses) {
            if (isBlocked(address)) {
                throw new InvalidTargetException("URL resolves to a private or reserved address");
            }
        }
    }

    static boolean isBlocked(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress()
                || a.isSiteLocalAddress() || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) {
            return isBlockedV4(b);
        }
        if (a instanceof Inet6Address) {
            int first = b[0] & 0xff;
            if ((first & 0xfe) == 0xfc) {
                return true; // fc00::/7 unique local
            }
            if (isPrefixZero(b, 10) && (b[10] & 0xff) == 0xff && (b[11] & 0xff) == 0xff) {
                return isBlockedV4(tail(b)); // ::ffff:a.b.c.d mapped
            }
            if (isPrefixZero(b, 12)) {
                return true; // ::a.b.c.d compatible / unspecified
            }
            if ((b[0] & 0xff) == 0x00 && (b[1] & 0xff) == 0x64 && (b[2] & 0xff) == 0xff && (b[3] & 0xff) == 0x9b) {
                return isBlockedV4(tail(b)); // 64:ff9b::/96 NAT64
            }
            if ((b[0] & 0xff) == 0x20 && (b[1] & 0xff) == 0x01 && (b[2] & 0xff) == 0x0d && (b[3] & 0xff) == 0xb8) {
                return true; // 2001:db8::/32 documentation
            }
        }
        return false;
    }

    private static boolean isBlockedV4(byte[] b) {
        int o0 = b[0] & 0xff;
        int o1 = b[1] & 0xff;
        int o2 = b[2] & 0xff;
        return o0 == 0                                   // 0.0.0.0/8
                || o0 == 10                              // 10.0.0.0/8
                || o0 == 127                             // loopback
                || (o0 == 100 && (o1 & 0xc0) == 64)      // 100.64.0.0/10 CGNAT
                || (o0 == 169 && o1 == 254)              // link-local, cloud metadata
                || (o0 == 172 && (o1 & 0xf0) == 16)      // 172.16.0.0/12
                || (o0 == 192 && o1 == 168)              // 192.168.0.0/16
                || (o0 == 192 && o1 == 0 && o2 == 0)     // 192.0.0.0/24
                || (o0 == 192 && o1 == 0 && o2 == 2)     // TEST-NET-1
                || (o0 == 198 && (o1 & 0xfe) == 18)      // 198.18.0.0/15 benchmarking
                || (o0 == 198 && o1 == 51 && o2 == 100)  // TEST-NET-2
                || (o0 == 203 && o1 == 0 && o2 == 113)   // TEST-NET-3
                || o0 >= 224;                            // multicast, reserved, broadcast
    }

    private static boolean isPrefixZero(byte[] b, int len) {
        for (int i = 0; i < len; i++) {
            if (b[i] != 0) {
                return false;
            }
        }
        return true;
    }

    private static byte[] tail(byte[] b) {
        return new byte[]{b[12], b[13], b[14], b[15]};
    }
}
