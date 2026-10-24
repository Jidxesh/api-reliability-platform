package dev.jidnesh.arp.monitoring;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import java.io.ByteArrayInputStream;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLSession;

/** Answers every request with a 302 to a fixed Location; counts calls. Never touches the network. */
class FakeRedirectClient extends HttpClient {

    private final String location;
    int calls;

    FakeRedirectClient(String location) {
        this.location = location;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) {
        calls++;
        HttpHeaders headers = HttpHeaders.of(Map.of("Location", List.of(location)), (a, b) -> true);
        return (HttpResponse<T>) new HttpResponse<Object>() {
            public int statusCode() { return 302; }
            public HttpRequest request() { return request; }
            public Optional<HttpResponse<Object>> previousResponse() { return Optional.empty(); }
            public HttpHeaders headers() { return headers; }
            public Object body() { return new ByteArrayInputStream(new byte[0]); }
            public Optional<SSLSession> sslSession() { return Optional.empty(); }
            public URI uri() { return request.uri(); }
            public Version version() { return Version.HTTP_1_1; }
        };
    }

    @Override public Optional<CookieHandler> cookieHandler() { return Optional.empty(); }
    @Override public Optional<Duration> connectTimeout() { return Optional.empty(); }
    @Override public Redirect followRedirects() { return Redirect.NEVER; }
    @Override public Optional<ProxySelector> proxy() { return Optional.empty(); }
    @Override public SSLContext sslContext() { return null; }
    @Override public SSLParameters sslParameters() { return null; }
    @Override public Optional<Authenticator> authenticator() { return Optional.empty(); }
    @Override public Version version() { return Version.HTTP_1_1; }
    @Override public Optional<Executor> executor() { return Optional.empty(); }
    @Override public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest r, HttpResponse.BodyHandler<T> h) {
        throw new UnsupportedOperationException();
    }
    @Override public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest r, HttpResponse.BodyHandler<T> h,
                                                                     HttpResponse.PushPromiseHandler<T> p) {
        throw new UnsupportedOperationException();
    }
}
