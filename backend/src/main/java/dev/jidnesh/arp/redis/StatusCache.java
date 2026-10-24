package dev.jidnesh.arp.redis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Latest-status cache. Purely an accelerator: every failure is logged and swallowed, and callers
 * fall back to PostgreSQL.
 */
@Component
public class StatusCache {

    private static final Logger log = LoggerFactory.getLogger(StatusCache.class);
    private static final String PREFIX = "arp:status:";
    private static final Duration MIN_TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public StatusCache(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    /** Stores the status if it is newer than what is cached. TTL is a few check intervals. */
    public void put(UUID endpointId, LatestStatus status, int intervalSeconds) {
        try {
            Optional<LatestStatus> existing = get(endpointId);
            if (existing.isPresent() && existing.get().checkedAt().isAfter(status.checkedAt())) {
                return;
            }
            Duration ttl = Duration.ofSeconds(intervalSeconds * 3L);
            redis.opsForValue().set(key(endpointId), mapper.writeValueAsString(status),
                    ttl.compareTo(MIN_TTL) < 0 ? MIN_TTL : ttl);
        } catch (Exception e) {
            log.warn("Status cache write failed for {}: {}", endpointId, e.toString());
        }
    }

    public Optional<LatestStatus> get(UUID endpointId) {
        try {
            String json = redis.opsForValue().get(key(endpointId));
            return Optional.ofNullable(json == null ? null : parse(json));
        } catch (Exception e) {
            log.warn("Status cache read failed for {}: {}", endpointId, e.toString());
            return Optional.empty();
        }
    }

    public Map<UUID, LatestStatus> getAll(Collection<UUID> endpointIds) {
        Map<UUID, LatestStatus> out = new HashMap<>();
        if (endpointIds.isEmpty()) {
            return out;
        }
        try {
            List<UUID> ids = List.copyOf(endpointIds);
            List<String> values = redis.opsForValue().multiGet(ids.stream().map(StatusCache::key).toList());
            if (values == null) {
                return out;
            }
            for (int i = 0; i < ids.size(); i++) {
                String json = values.get(i);
                if (json != null) {
                    out.put(ids.get(i), parse(json));
                }
            }
        } catch (Exception e) {
            log.warn("Status cache multi-read failed: {}", e.toString());
            out.clear();
        }
        return out;
    }

    public void evict(UUID endpointId) {
        try {
            redis.delete(key(endpointId));
        } catch (Exception e) {
            log.warn("Status cache evict failed for {}: {}", endpointId, e.toString());
        }
    }

    private LatestStatus parse(String json) throws JsonProcessingException {
        return mapper.readValue(json, LatestStatus.class);
    }

    private static String key(UUID id) {
        return PREFIX + id;
    }
}
