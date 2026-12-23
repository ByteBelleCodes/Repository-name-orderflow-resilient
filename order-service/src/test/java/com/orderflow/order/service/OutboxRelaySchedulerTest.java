package com.orderflow.order.service;

import com.orderflow.order.domain.OutboxEvent;
import com.orderflow.order.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxRelaySchedulerTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void relayPublishesPendingEventAndMarksPublished() {
        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(
                outboxEventRepository, rabbitTemplate, "orderflow.exchange", "order.created", 25
        );
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(), "Order", UUID.randomUUID(), "order.created", "{\"test\":true}", "corr-123"
        );
        when(outboxEventRepository.findPendingForRelay(25)).thenReturn(List.of(event));

        scheduler.relayPendingEvents();

        verify(rabbitTemplate).send(eq("orderflow.exchange"), eq("order.created"), any(Message.class));
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.STATUS_PUBLISHED);
        assertThat(event.getPublishedAt()).isNotNull();
        verify(outboxEventRepository).save(event);
    }

    @Test
    void relayRecordsFailureWhenBrokerThrows() {
        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(
                outboxEventRepository, rabbitTemplate, "orderflow.exchange", "order.created", 25
        );
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(), "Order", UUID.randomUUID(), "order.created", "{\"test\":true}", "corr-123"
        );
        when(outboxEventRepository.findPendingForRelay(25)).thenReturn(List.of(event));
        doThrow(new RuntimeException("Broker down"))
                .when(rabbitTemplate).send(any(), any(), any(Message.class));

        scheduler.relayPendingEvents();

        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getLastError()).isEqualTo("Broker down");
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.STATUS_PENDING);
        verify(outboxEventRepository).save(event);
    }
}
