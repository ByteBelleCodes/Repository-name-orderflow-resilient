package com.orderflow.payment.service;

import com.orderflow.payment.domain.DlqAuditRecord;
import com.orderflow.payment.domain.DlqStatus;
import com.orderflow.payment.dto.ReplayResponse;
import com.orderflow.payment.repository.DlqAuditRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DlqServiceTest {

    @Mock
    private DlqAuditRepository dlqAuditRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void replayByIdRepublishesAndMarksRecordReplayed() {
        DlqService dlqService = new DlqService(
                dlqAuditRepository, rabbitTemplate, "orderflow.exchange", "order.created"
        );
        DlqAuditRecord record = new DlqAuditRecord(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "corr-1",
                "{\"orderId\":\"123\"}", "POISON_MESSAGE", "Simulated failure"
        );
        when(dlqAuditRepository.findById(record.getId())).thenReturn(Optional.of(record));

        ReplayResponse response = dlqService.replayById(record.getId());

        assertThat(response.replayedCount()).isEqualTo(1);
        assertThat(record.getStatus()).isEqualTo(DlqStatus.REPLAYED);
        assertThat(record.getReplayCount()).isEqualTo(1);
        assertThat(record.getReplayedAt()).isNotNull();
        verify(rabbitTemplate).send(eq("orderflow.exchange"), eq("order.created"), any(Message.class));
        verify(dlqAuditRepository).save(record);
    }

    @Test
    void replayAllOpenReplaysAllOpenRecords() {
        DlqService dlqService = new DlqService(
                dlqAuditRepository, rabbitTemplate, "orderflow.exchange", "order.created"
        );
        DlqAuditRecord r1 = new DlqAuditRecord(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "c1", "{}", "POISON_MESSAGE", "err1"
        );
        DlqAuditRecord r2 = new DlqAuditRecord(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "c2", "{}", "POISON_MESSAGE", "err2"
        );
        when(dlqAuditRepository.findByStatusOrderByFailedAtAsc(DlqStatus.OPEN)).thenReturn(List.of(r1, r2));

        ReplayResponse response = dlqService.replayAllOpen();

        assertThat(response.replayedCount()).isEqualTo(2);
        verify(rabbitTemplate, times(2)).send(eq("orderflow.exchange"), eq("order.created"), any(Message.class));
    }
}
