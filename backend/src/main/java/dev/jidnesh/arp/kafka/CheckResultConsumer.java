package dev.jidnesh.arp.kafka;

import dev.jidnesh.arp.config.ConditionalOnRole;
import dev.jidnesh.arp.metrics.ResultIngestionService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnRole(ConditionalOnRole.PROCESSOR)
public class CheckResultConsumer {

    private final ResultIngestionService ingestion;

    public CheckResultConsumer(ResultIngestionService ingestion) {
        this.ingestion = ingestion;
    }

    @KafkaListener(topics = KafkaTopics.CHECK_RESULTS, groupId = "arp-results", concurrency = "3")
    public void onResult(CheckResultEvent event) {
        ingestion.ingest(event);
    }
}
