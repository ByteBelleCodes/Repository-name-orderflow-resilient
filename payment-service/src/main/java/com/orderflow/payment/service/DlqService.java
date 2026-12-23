package com.orderflow.payment.service;

import com.orderflow.payment.config.CorrelationIdFilter;
import com.orderflow.payment.domain.DlqAuditRecord;
import com.orderflow.payment.domain.DlqStatus;
import com.orderflow.payment.dto.DlqRecordResponse;
import com.orderflow.payment.dto.ReplayResponse;
import com.orderflow.payment.repository.DlqAuditRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Service
public class DlqService {

    private static final Logger log = LoggerFactory.getLogger(DlqService.class);

    private final DlqAuditRepository dlqAuditRepository;
    private final RabbitTemplate rabbitTemplate;
    private final String exchangeName;
    private final String orderCreatedRoutingKey;

    public DlqService(DlqAuditRepository dlqAuditRepository,
                      RabbitTemplate rabbitTemplate,
                      @Value("${orderflow.messaging.exchange}") String exchangeName,
                      @Value("${orderflow.messaging.order-created-routing-key}") String orderCreatedRoutingKey) {
        this.dlqAuditRepository = dlqAuditRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.exchangeName = exchangeName;
        this.orderCreatedRoutingKey = orderCreatedRoutingKey;
    }

    @Transactional(readOnly = true)
    public List<DlqRecordResponse> listDlqRecords() {
        return dlqAuditRepository.findAllByOrderByFailedAtDesc().stream()
                .map(DlqRecordResponse::from)
                .toList();
    }

    @Transactional
    public ReplayResponse replayById(UUID id) {
        DlqAuditRecord record = dlqAuditRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("DLQ record not found: " + id));
        republish(record);
        record.markReplayed();
        dlqAuditRepository.save(record);
        log.info("Replayed DLQ message: dlqId={} orderId={} replayCount={}",
                record.getId(), record.getOrderId(), record.getReplayCount());
        return new ReplayResponse(1, "Replayed DLQ record for order " + record.getOrderId());
    }

    @Transactional
    public ReplayResponse replayAllOpen() {
        List<DlqAuditRecord> openRecords = dlqAuditRepository.findByStatusOrderByFailedAtAsc(DlqStatus.OPEN);
        for (DlqAuditRecord record : openRecords) {
            republish(record);
            record.markReplayed();
            dlqAuditRepository.save(record);
        }
        log.info("Replayed {} open DLQ messages", openRecords.size());
        return new ReplayResponse(openRecords.size(),
                "Replayed " + openRecords.size() + " open DLQ message(s)");
    }

    private void republish(DlqAuditRecord record) {
        Message message = MessageBuilder
                .withBody(record.getPayload().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setMessageId(record.getEventId().toString())
                .setHeader(CorrelationIdFilter.HEADER_NAME, record.getCorrelationId())
                .setHeader("X-DLQ-Replayed", "true")
                .build();
        rabbitTemplate.send(exchangeName, orderCreatedRoutingKey, message);
    }
}
