package dev.jidnesh.arp.monitoring;

import org.springframework.stereotype.Component;

import javax.net.ssl.SSLException;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Optional;

/**
 * Runs one HTTP check. Never throws: every failure becomes a DOWN outcome.
 * <p>
 * Redirects are followed only when the endpoint opts in. The HTTP client itself never follows
 * them: each hop is resolved here and re-validated by {@link TargetGuard}, so a public URL cannot
 * bounce the check to a private address. The endpoint's timeout covers the whole chain.
 */
@Component
public class HttpCheckExecutor {

    static final int MAX_REDIRECTS = 5;
    private static final String USER_AGENT = "ARP-Monitor/0.1 (+https://github.com/jidnesh/api-reliability-platform)";

    private final HttpClient client;
    private final TargetGuard guard;

    public HttpCheckExecutor(HttpClient monitoringHttpClient, TargetGuard guard) {
        this.client = monitoringHttpClient;
        this.guard = guard;
    }

    public CheckOutcome check(DueEndpoint target) {
        URI uri;
        try {
            uri = URI.create(target.url());
            guard.checkBeforeRequest(uri);
        } catch (InvalidTargetException e) {
            return CheckOutcome.down(null, null, "Blocked: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return CheckOutcome.down(null, null, "Invalid URL");
        }

        long start = System.nanoTime();
        long deadline = start + Duration.ofMillis(target.timeoutMs()).toNanos();
        String method = target.method().name();
        int hops = 0;
        try {
            while (true) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    throw new HttpTimeoutException("deadline exceeded");
                }
                HttpRequest request = HttpRequest.newBuilder(uri)
                        .method(method, HttpRequest.BodyPublishers.noBody())
                        .timeout(Duration.ofNanos(remaining))
                        .header("User-Agent", USER_AGENT)
                        .build();
                // Latency is time to response headers; bodies are closed unread.
                HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                int status = response.statusCode();
                response.body().close();

                Optional<String> location = response.headers().firstValue("Location");
                if (!target.followRedirects() || !isRedirect(status) || location.isEmpty()) {
                    return HealthRule.evaluate(target.expectedStatus(), status, elapsedMs(start));
                }
                if (++hops > MAX_REDIRECTS) {
                    return CheckOutcome.down(elapsedMs(start), status,
                            "Too many redirects (more than " + MAX_REDIRECTS + ")");
                }
                try {
                    uri = guard.validateForRegistration(stripFragment(uri.resolve(location.get())));
                } catch (InvalidTargetException e) {
                    return CheckOutcome.down(elapsedMs(start), status, "Blocked redirect: " + e.getMessage());
                } catch (IllegalArgumentException e) {
                    return CheckOutcome.down(elapsedMs(start), status, "Invalid redirect location");
                }
                method = methodAfterRedirect(status, method);
            }
        } catch (HttpConnectTimeoutException e) {
            return CheckOutcome.down(elapsedMs(start), null, "Connection timed out");
        } catch (HttpTimeoutException e) {
            return CheckOutcome.down(elapsedMs(start), null, "Timed out after " + target.timeoutMs() + " ms");
        } catch (ConnectException e) {
            return CheckOutcome.down(elapsedMs(start), null, "Connection failed");
        } catch (SSLException e) {
            return CheckOutcome.down(elapsedMs(start), null, "TLS error: " + truncate(e.getMessage()));
        } catch (IOException e) {
            return CheckOutcome.down(elapsedMs(start), null, "I/O error: " + truncate(e.toString()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CheckOutcome.down(null, null, "Check interrupted");
        }
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    /** Browser semantics: 303 always becomes GET; 301/302 turn POST into GET; 307/308 keep the method. */
    static String methodAfterRedirect(int status, String method) {
        if ("HEAD".equals(method)) {
            return method;
        }
        if (status == 303 || ((status == 301 || status == 302) && "POST".equals(method))) {
            return "GET";
        }
        return method;
    }

    private static String stripFragment(URI uri) {
        String s = uri.toString();
        int hash = s.indexOf('#');
        return hash < 0 ? s : s.substring(0, hash);
    }

    private static int elapsedMs(long startNanos) {
        return (int) Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
    }

    private static String truncate(String s) {
        if (s == null) {
            return "unknown";
        }
        return s.length() > 200 ? s.substring(0, 200) : s;
    }
}
