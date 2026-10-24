package dev.jidnesh.arp.incident;

import dev.jidnesh.arp.incident.dto.IncidentResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    Optional<Incident> findByEndpointIdAndStatus(UUID endpointId, IncidentStatus status);

    /**
     * Compare-and-set close. Returns 0 if the incident was already resolved, so a manual and an
     * automatic resolve racing each other produce exactly one RESOLVED event.
     */
    @Modifying
    @Query("""
            update Incident i set i.status = dev.jidnesh.arp.incident.IncidentStatus.RESOLVED,
                   i.resolvedAt = :at, i.resolution = :resolution
             where i.id = :id and i.status = dev.jidnesh.arp.incident.IncidentStatus.OPEN
            """)
    int resolve(UUID id, Instant at, IncidentResolution resolution);

    @Query(value = """
            select new dev.jidnesh.arp.incident.dto.IncidentResponse(
                   i.id, i.endpointId, e.name, e.url, i.status, i.startedAt, i.resolvedAt, i.failureReason,
                   i.resolution)
              from Incident i join Endpoint e on e.id = i.endpointId
             where e.userId = :userId
               and (:status is null or i.status = :status)
               and (:endpointId is null or i.endpointId = :endpointId)
             order by i.startedAt desc
            """, countQuery = """
            select count(i) from Incident i join Endpoint e on e.id = i.endpointId
             where e.userId = :userId
               and (:status is null or i.status = :status)
               and (:endpointId is null or i.endpointId = :endpointId)
            """)
    Page<IncidentResponse> search(UUID userId, IncidentStatus status, UUID endpointId, Pageable pageable);

    @Query("""
            select i from Incident i join Endpoint e on e.id = i.endpointId
             where i.id = :id and e.userId = :userId
            """)
    Optional<Incident> findOwned(UUID id, UUID userId);

    @Query("""
            select count(i) from Incident i join Endpoint e on e.id = i.endpointId
             where e.userId = :userId and i.status = dev.jidnesh.arp.incident.IncidentStatus.OPEN
            """)
    long countOpen(UUID userId);
}
