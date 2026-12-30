package com.portfolio.fincore.operations;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.backoff.FixedBackOff;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "fincore.events.enabled", havingValue = "true")
class KafkaDelivery {
    private static final String TOPIC = "fincore.transfer-completed.v1";
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransferEvents events;

    KafkaDelivery(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka, TransferEvents events) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.events = events;
    }

    @Bean
    NewTopic transferCompletedTopic() { return TopicBuilder.name(TOPIC).partitions(1).replicas(1).build(); }

    @Bean
    CommonErrorHandler deliveryErrors() {
        return new DefaultErrorHandler(new FixedBackOff(2000, FixedBackOff.UNLIMITED_ATTEMPTS));
    }

    @Scheduled(fixedDelayString = "${fincore.events.delay-ms:1500}")
    @Transactional
    public void publish() {
        var ready = jdbc.query("""
            SELECT id,aggregate_id,payload::text FROM outbox_events WHERE published_at IS NULL
            ORDER BY created_at,id LIMIT 1 FOR UPDATE SKIP LOCKED
            """, (rs, row) -> new Pending(rs.getObject("id", UUID.class), rs.getObject("aggregate_id", UUID.class),
            rs.getString("payload")));
        for (var event : ready) {
            try {
                kafka.send(TOPIC, event.transferId().toString(), event.payload()).get(12, TimeUnit.SECONDS);
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Outbox publish interrupted", failure);
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException failure) {
                throw new IllegalStateException("Outbox publish unconfirmed", failure);
            }
            jdbc.update("UPDATE outbox_events SET published_at = CURRENT_TIMESTAMP WHERE id = ?", event.id());
        }
    }

    @KafkaListener(topics = TOPIC)
    public void receive(String event) throws com.fasterxml.jackson.core.JsonProcessingException {
        events.consume(event);
    }

    private record Pending(UUID id, UUID transferId, String payload) {}
}
