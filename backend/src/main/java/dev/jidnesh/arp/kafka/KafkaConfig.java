package dev.jidnesh.arp.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.util.backoff.ExponentialBackOff;

@Configuration
public class KafkaConfig {

    private final int replicas;
    private final int maxPartitions;

    /**
     * @param maxPartitions caps each topic's partition count, for hosted plans that limit
     *     partitions (free tiers). Non-positive means no cap.
     */
    public KafkaConfig(
            @Value("${arp.kafka.replicas:1}") int replicas,
            @Value("${arp.kafka.max-partitions:0}") int maxPartitions) {
        this.replicas = replicas;
        this.maxPartitions = maxPartitions;
    }

    @Bean
    KafkaAdmin.NewTopics arpTopics() {
        return new KafkaAdmin.NewTopics(
                topic(KafkaTopics.CHECK_RESULTS, 6),
                topic(KafkaTopics.CHECK_RESULTS + KafkaTopics.DLT_SUFFIX, 6),
                topic(KafkaTopics.INCIDENT_EVENTS, 3),
                topic(KafkaTopics.INCIDENT_EVENTS + KafkaTopics.DLT_SUFFIX, 3));
    }

    /**
     * Retries a failing record a few times with backoff, then parks it on the topic's DLT so one
     * poison message can't block its partition. Deserialization failures skip straight to the DLT.
     */
    @Bean
    CommonErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> template) {
        ExponentialBackOff backOff = new ExponentialBackOff(500, 2.0);
        backOff.setMaxElapsedTime(10_000);
        DefaultErrorHandler handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template), backOff);
        handler.addNotRetryableExceptions(DeserializationException.class, IllegalArgumentException.class);
        return handler;
    }

    private NewTopic topic(String name, int partitions) {
        int effective = maxPartitions > 0 ? Math.min(partitions, maxPartitions) : partitions;
        return TopicBuilder.name(name).partitions(effective).replicas(replicas).build();
    }
}
