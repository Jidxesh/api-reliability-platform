package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.config.ArpProperties;
import dev.jidnesh.arp.config.ConditionalOnRole;
import dev.jidnesh.arp.endpoint.EndpointStatus;
import dev.jidnesh.arp.kafka.CheckResultEvent;
import dev.jidnesh.arp.kafka.CheckResultPublisher;
import dev.jidnesh.arp.redis.LatestStatus;
import dev.jidnesh.arp.redis.StatusCache;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Worker loop: claim due endpoints, run each check on a virtual thread, cache the result in Redis
 * and publish it to Kafka. A semaphore caps in-flight checks, and the loop only claims as many
 * endpoints as it has free permits, so slow targets cause backpressure rather than a pile-up.
 */
@Component
@ConditionalOnRole(ConditionalOnRole.WORKER)
public class CheckScheduler implements SchedulingConfigurer {

    private static final Duration INITIAL_DELAY = Duration.ofSeconds(1);

    private static final Logger log = LoggerFactory.getLogger(CheckScheduler.class);

    private final DueEndpointClaimer claimer;
    private final HttpCheckExecutor executor;
    private final StatusCache statusCache;
    private final CheckResultPublisher publisher;
    private final Clock clock;
    private final Duration pollInterval;
    private final int batchSize;
    private final Semaphore permits;
    private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
    private final Counter upCounter;
    private final Counter downCounter;
    private final Timer latency;

    public CheckScheduler(DueEndpointClaimer claimer, HttpCheckExecutor executor, StatusCache statusCache,
                          CheckResultPublisher publisher, Clock clock, ArpProperties props, MeterRegistry meters) {
        this.claimer = claimer;
        this.executor = executor;
        this.statusCache = statusCache;
        this.publisher = publisher;
        this.clock = clock;
        this.pollInterval = props.monitoring().pollInterval();
        this.batchSize = props.monitoring().batchSize();
        this.permits = new Semaphore(props.monitoring().maxConcurrency());
        this.upCounter = meters.counter("arp.checks", "status", "UP");
        this.downCounter = meters.counter("arp.checks", "status", "DOWN");
        this.latency = Timer.builder("arp.check.latency").publishPercentileHistogram().register(meters);
        meters.gauge("arp.checks.in_flight", permits,
                p -> props.monitoring().maxConcurrency() - p.availablePermits());
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(new FixedDelayTask(this::tick, pollInterval, INITIAL_DELAY));
    }

    void tick() {
        int free = permits.availablePermits();
        if (free == 0) {
            return;
        }
        List<DueEndpoint> due;
        try {
            due = claimer.claim(Math.min(batchSize, free));
        } catch (Exception e) {
            log.warn("Claiming due endpoints failed: {}", e.toString());
            return;
        }
        for (DueEndpoint target : due) {
            permits.acquireUninterruptibly();
            try {
                pool.execute(() -> {
                    try {
                        run(target);
                    } finally {
                        permits.release();
                    }
                });
            } catch (RuntimeException e) {
                permits.release();
                throw e;
            }
        }
    }

    void run(DueEndpoint target) {
        try {
            CheckOutcome outcome = executor.check(target);
            // Postgres stores microseconds; truncating here keeps the cached and persisted
            // timestamps identical, so freshness comparisons between them are exact.
            var checkedAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
            var event = new CheckResultEvent(UUID.randomUUID(), target.id(), checkedAt, outcome.status(),
                    outcome.responseTimeMs(), outcome.statusCode(), outcome.error());
            record(outcome);
            statusCache.put(target.id(), new LatestStatus(outcome.status(), outcome.responseTimeMs(),
                    outcome.statusCode(), outcome.error(), event.checkedAt()), target.intervalSeconds());
            publisher.publish(event);
        } catch (Exception e) {
            log.error("Check for endpoint {} failed unexpectedly", target.id(), e);
        }
    }

    private void record(CheckOutcome outcome) {
        (outcome.status() == EndpointStatus.UP ? upCounter : downCounter).increment();
        if (outcome.responseTimeMs() != null) {
            latency.record(Duration.ofMillis(outcome.responseTimeMs()));
        }
    }

    @PreDestroy
    void shutdown() throws InterruptedException {
        pool.shutdown();
        if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
            pool.shutdownNow();
        }
    }
}
