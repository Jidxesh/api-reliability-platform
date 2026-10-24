package dev.jidnesh.arp.endpoint;

import dev.jidnesh.arp.endpoint.dto.EndpointRequest;
import dev.jidnesh.arp.endpoint.dto.EndpointResponse;
import dev.jidnesh.arp.exception.ConflictException;
import dev.jidnesh.arp.exception.NotFoundException;
import dev.jidnesh.arp.monitoring.StatusMatcher;
import dev.jidnesh.arp.monitoring.TargetGuard;
import dev.jidnesh.arp.redis.LatestStatus;
import dev.jidnesh.arp.redis.StatusCache;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class EndpointService {

    private final EndpointRepository endpoints;
    private final TargetGuard targetGuard;
    private final StatusCache statusCache;
    private final Clock clock;

    public EndpointService(EndpointRepository endpoints, TargetGuard targetGuard, StatusCache statusCache,
                           Clock clock) {
        this.endpoints = endpoints;
        this.targetGuard = targetGuard;
        this.statusCache = statusCache;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<EndpointResponse> list(UUID userId) {
        List<Endpoint> all = endpoints.findAllByUserIdOrderByCreatedAtAsc(userId);
        Map<UUID, LatestStatus> cached = statusCache.getAll(all.stream().map(Endpoint::getId).toList());
        return all.stream().map(e -> toResponse(e, cached.get(e.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public EndpointResponse get(UUID userId, UUID id) {
        Endpoint e = owned(userId, id);
        return toResponse(e, statusCache.get(id).orElse(null));
    }

    @Transactional
    public EndpointResponse create(UUID userId, EndpointRequest req) {
        String url = targetGuard.validateForRegistration(req.url()).toString();
        Endpoint e = new Endpoint(userId, clock.instant());
        apply(e, req, url);
        e.setActive(req.active() == null || req.active());
        e.setFollowRedirects(Boolean.TRUE.equals(req.followRedirects()));
        return toResponse(endpoints.saveAndFlush(e), null);
    }

    @Transactional
    public EndpointResponse update(UUID userId, UUID id, EndpointRequest req) {
        Endpoint e = owned(userId, id);
        String url = targetGuard.validateForRegistration(req.url()).toString();
        boolean scheduleChanged = !url.equals(e.getUrl())
                || e.getIntervalSeconds() != req.intervalSeconds()
                || (req.active() != null && req.active() && !e.isActive());
        apply(e, req, url);
        if (req.active() != null) {
            e.setActive(req.active());
        }
        if (req.followRedirects() != null) {
            e.setFollowRedirects(req.followRedirects());
        }
        Instant now = clock.instant();
        if (scheduleChanged) {
            e.setNextCheckAt(now);
        }
        e.setUpdatedAt(now);
        return toResponse(endpoints.saveAndFlush(e), statusCache.get(id).orElse(null));
    }

    /**
     * Makes the endpoint due immediately; the worker picks it up on its next poll (within
     * {@code arp.monitoring.poll-interval}).
     */
    @Transactional
    public void checkNow(UUID userId, UUID id) {
        if (!owned(userId, id).isActive()) {
            throw new ConflictException("Endpoint is paused. Resume it to run checks");
        }
        endpoints.markDueNow(id);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        Endpoint e = owned(userId, id);
        endpoints.delete(e);
        statusCache.evict(id);
    }

    /** 404 rather than 403 for other users' endpoints so IDs can't be probed. */
    Endpoint owned(UUID userId, UUID id) {
        return endpoints.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Endpoint not found"));
    }

    public void requireOwned(UUID userId, UUID id) {
        if (!endpoints.existsByIdAndUserId(id, userId)) {
            throw new NotFoundException("Endpoint not found");
        }
    }

    private static void apply(Endpoint e, EndpointRequest req, String url) {
        e.setName(req.name().trim());
        e.setUrl(url);
        e.setHttpMethod(req.httpMethod());
        e.setIntervalSeconds(req.intervalSeconds());
        e.setTimeoutMs(req.timeoutMs());
        e.setExpectedStatus(StatusMatcher.parse(req.expectedStatus()).spec());
    }

    static EndpointResponse toResponse(Endpoint e, LatestStatus cached) {
        // Prefer the cache when it is at least as fresh as the database row.
        boolean useCache = cached != null
                && (e.getLastCheckedAt() == null || !cached.checkedAt().isBefore(e.getLastCheckedAt()));
        return new EndpointResponse(
                e.getId(), e.getName(), e.getUrl(), e.getHttpMethod(), e.getIntervalSeconds(), e.getTimeoutMs(),
                e.getExpectedStatus(), e.isFollowRedirects(), e.isActive(),
                useCache ? cached.status() : e.getCurrentStatus(),
                useCache ? cached.responseTimeMs() : null,
                useCache ? cached.statusCode() : null,
                useCache ? cached.error() : null,
                useCache ? cached.checkedAt() : e.getLastCheckedAt(),
                e.getCreatedAt(), e.getUpdatedAt());
    }
}
