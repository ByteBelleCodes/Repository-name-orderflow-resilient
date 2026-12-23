package com.orderflow.order.service;

import com.orderflow.order.config.CorrelationIdFilter;
import com.orderflow.order.domain.OutboxEvent;
import com.orderflow.order.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final OutboxEventRepository outboxEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final String exchangeName;
    private final String routingKey;
    private final int batchSize;

    public OutboxRelayScheduler(OutboxEventRepository outboxEventRepository,
                                RabbitTemplate rabbitTemplate,
                                @Value("${orderflow.messaging.exchange}") String exchangeName,
                                @Value("${orderflow.messaging.order-created-routing-key}") String routingKey,
                                @Value("${orderflow.outbox.batch-size:25}") int batchSize) {
        this.outboxEventRepository = outboxEventRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.exchangeName = exchangeName;
        this.routingKey = routingKey;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${orderflow.outbox.poll-interval-ms:1000}")
    @Transactional
    public void relayPendingEvents() {
        List<OutboxEvent> pending = outboxEventRepository.findPendingForRelay(batchSize);
        if (pending.isEmpty()) {
            return;
        }

        for (OutboxEvent event : pending) {
            MDC.put(CorrelationIdFilter.MDC_KEY, event.getCorrelationId());
            try {
                Message message = MessageBuilder
                        .withBody(event.getPayload().getBytes(StandardCharsets.UTF_8))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                        .setMessageId(event.getId().toString())
                        .setHeader(CorrelationIdFilter.HEADER_NAME, event.getCorrelationId())
                        .setHeader("X-Event-Type", event.getEventType())
                        .build();

                rabbitTemplate.send(exchangeName, routingKey, message);
                event.markPublished();
                log.info("Outbox relay published eventId={} orderId={}", event.getId(), event.getAggregateId());
            } catch (Exception ex) {
                event.recordFailure(ex.getMessage());
                log.error("Outbox relay failed for eventId={} attempt={}: {}",
                        event.getId(), event.getRetryCount(), ex.getMessage());
            } finally {
                outboxEventRepository.save(event);
                MDC.remove(CorrelationIdFilter.MDC_KEY);
            }
        }
    }
}
