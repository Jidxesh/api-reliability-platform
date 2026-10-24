package dev.jidnesh.arp.redis;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Latest-status cache. Purely an accelerator: every failure is logged and swallowed, and callers
 * fall back to PostgreSQL.
 * <p>
 * Values are stored as {@code <epochMicros>|<json>}. The prefix lets a Lua script do an atomic
 * "write only if newer" in a single round trip, so concurrent workers can't overwrite a fresh
 * status with a stale one.
 */
@Component
public class StatusCache {

    private static final Logger log = LoggerFactory.getLogger(StatusCache.class);
    private static final String PREFIX = "arp:st:";
    private static final Duration MIN_TTL = Duration.ofMinutes(10);

    /** KEYS[1]=key, ARGV[1]=value, ARGV[2]=epoch micros of value, ARGV[3]=ttl seconds. */
    private static final RedisScript<Long> PUT_IF_NEWER = RedisScript.of("""
            local cur = redis.call('GET', KEYS[1])
            if cur then
              local ts = tonumber(string.match(cur, '^(%d+)|'))
              if ts and ts > tonumber(ARGV[2]) then return 0 end
            end
            redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[3])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public StatusCache(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    /** Stores the status unless a newer one is already cached. TTL is a few check intervals. */
    public void put(UUID endpointId, LatestStatus status, int intervalSeconds) {
        try {
            long micros = ChronoUnit.MICROS.between(Instant.EPOCH, status.checkedAt());
            Duration ttl = Duration.ofSeconds(intervalSeconds * 3L);
            long ttlSeconds = (ttl.compareTo(MIN_TTL) < 0 ? MIN_TTL : ttl).toSeconds();
            String value = micros + "|" + mapper.writeValueAsString(status);
            redis.execute(PUT_IF_NEWER, List.of(key(endpointId)), value, Long.toString(micros),
                    Long.toString(ttlSeconds));
        } catch (Exception e) {
            log.warn("Status cache write failed for {}: {}", endpointId, e.toString());
        }
    }

    public Optional<LatestStatus> get(UUID endpointId) {
        try {
            return Optional.ofNullable(parse(redis.opsForValue().get(key(endpointId))));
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
                LatestStatus status = parse(values.get(i));
                if (status != null) {
                    out.put(ids.get(i), status);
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

    private LatestStatus parse(String raw) throws Exception {
        if (raw == null) {
            return null;
        }
        int sep = raw.indexOf('|');
        return mapper.readValue(sep < 0 ? raw : raw.substring(sep + 1), LatestStatus.class);
    }

    private static String key(UUID id) {
        return PREFIX + id;
    }
}
