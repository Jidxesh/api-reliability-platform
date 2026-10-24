package dev.jidnesh.arp.endpoint;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EndpointRepository extends JpaRepository<Endpoint, UUID> {

    List<Endpoint> findAllByUserIdOrderByCreatedAtAsc(UUID userId);

    /** Ownership-scoped lookup. Every per-endpoint API call goes through this. */
    Optional<Endpoint> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByIdAndUserId(UUID id, UUID userId);

    @Modifying
    @Query(value = "UPDATE monitored_endpoints SET next_check_at = now() WHERE id = :id", nativeQuery = true)
    int markDueNow(UUID id);

    /**
     * Records the outcome of a check. Ignores results older than the one already applied, so
     * out-of-order or replayed events can't roll the status back.
     */
    @Modifying
    @Query(value = """
            UPDATE monitored_endpoints
               SET current_status = :status, last_checked_at = :checkedAt
             WHERE id = :id AND (last_checked_at IS NULL OR last_checked_at < :checkedAt)
            """, nativeQuery = true)
    int applyCheckResult(UUID id, String status, Instant checkedAt);
}
