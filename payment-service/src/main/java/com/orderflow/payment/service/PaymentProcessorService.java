package com.orderflow.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderflow.payment.config.CorrelationIdFilter;
import com.orderflow.payment.domain.*;
import com.orderflow.payment.dto.OrderCreatedEvent;
import com.orderflow.payment.dto.PaymentMetricsResponse;
import com.orderflow.payment.dto.PaymentResultEvent;
import com.orderflow.payment.exception.PoisonMessageException;
import com.orderflow.payment.exception.TransientPaymentException;
import com.orderflow.payment.repository.DlqAuditRepository;
import com.orderflow.payment.repository.PaymentRepository;
import com.orderflow.payment.repository.ProcessedEventRepository;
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
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class PaymentProcessorService {

    private static final Logger log = LoggerFactory.getLogger(PaymentProcessorService.class);

    private final PaymentRepository paymentRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final DlqAuditRepository dlqAuditRepository;
    private final FaultInjectionService faultInjectionService;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final String exchangeName;
    private final String succeededRoutingKey;
    private final String failedRoutingKey;
    private final AtomicLong duplicateEventsIgnored = new AtomicLong(0);

    public PaymentProcessorService(PaymentRepository paymentRepository,
                                   ProcessedEventRepository processedEventRepository,
                                   DlqAuditRepository dlqAuditRepository,
                                   FaultInjectionService faultInjectionService,
                                   RabbitTemplate rabbitTemplate,
                                   ObjectMapper objectMapper,
                                   @Value("${orderflow.messaging.exchange}") String exchangeName,
                                   @Value("${orderflow.messaging.payment-succeeded-routing-key}") String succeededRoutingKey,
                                   @Value("${orderflow.messaging.payment-failed-routing-key}") String failedRoutingKey) {
        this.paymentRepository = paymentRepository;
        this.processedEventRepository = processedEventRepository;
        this.dlqAuditRepository = dlqAuditRepository;
        this.faultInjectionService = faultInjectionService;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.exchangeName = exchangeName;
        this.succeededRoutingKey = succeededRoutingKey;
        this.failedRoutingKey = failedRoutingKey;
    }

    @Transactional
    public void processOrderCreated(OrderCreatedEvent event) {
        if (processedEventRepository.existsById(event.eventId())) {
            duplicateEventsIgnored.incrementAndGet();
            log.info("Duplicate event ignored (already processed): eventId={} orderId={}",
                    event.eventId(), event.orderId());
            return;
        }

        FaultMode mode = faultInjectionService.getMode();
        if (mode == FaultMode.POISON_MESSAGE) {
            recordDlqAudit(event, "POISON_MESSAGE",
                    "Injected poison message fault — routed directly to DLQ");
            publishPaymentResult(event, null, PaymentStatus.FAILED,
                    "Poison message rejected into Dead-Letter Queue");
            throw new PoisonMessageException("Injected poison message fault for orderId=" + event.orderId());
        }

        if (mode == FaultMode.TRANSIENT_FAILURE) {
            log.warn("Injected transient payment gateway failure for orderId={}", event.orderId());
            throw new TransientPaymentException("Simulated downstream gateway timeout for orderId=" + event.orderId());
        }

        if (mode == FaultMode.SLOW) {
            sleepQuietly(faultInjectionService.getDelayMs());
        }

        UUID paymentId = UUID.randomUUID();
        Payment payment = new Payment(
                paymentId,
                event.orderId(),
                event.customerId(),
                event.amount(),
                event.currency(),
                PaymentStatus.SUCCEEDED,
                null,
                event.correlationId()
        );
        paymentRepository.save(payment);
        processedEventRepository.save(new ProcessedEvent(
                event.eventId(), "order.created", event.orderId(), event.correlationId()
        ));

        publishPaymentResult(event, paymentId, PaymentStatus.SUCCEEDED, null);
        log.info("Payment SUCCEEDED: paymentId={} orderId={} amount={} {}",
                paymentId, event.orderId(), event.amount(), event.currency());
    }

    @Transactional
    public void recordDlqAudit(OrderCreatedEvent event, String errorType, String errorMessage) {
        DlqAuditRecord record = new DlqAuditRecord(
                UUID.randomUUID(),
                event.eventId(),
                event.orderId(),
                event.correlationId(),
                serialize(event),
                errorType,
                errorMessage
        );
        dlqAuditRepository.save(record);
        log.error("Recorded DLQ audit entry: dlqId={} orderId={} errorType={}",
                record.getId(), event.orderId(), errorType);
    }

    public void publishPaymentResult(OrderCreatedEvent event, UUID paymentId,
                                     PaymentStatus status, String failureReason) {
        PaymentResultEvent result = new PaymentResultEvent(
                UUID.randomUUID(),
                event.orderId(),
                paymentId,
                status.name(),
                failureReason,
                event.correlationId(),
                Instant.now()
        );
        String routingKey = status == PaymentStatus.SUCCEEDED ? succeededRoutingKey : failedRoutingKey;
        Message message = MessageBuilder
                .withBody(serialize(result).getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setHeader(CorrelationIdFilter.HEADER_NAME, event.correlationId())
                .build();
        rabbitTemplate.send(exchangeName, routingKey, message);
    }

    @Transactional(readOnly = true)
    public List<Payment> getRecentPayments() {
        return paymentRepository.findTop20ByOrderByProcessedAtDesc();
    }

    @Transactional(readOnly = true)
    public PaymentMetricsResponse getMetrics() {
        long succeeded = paymentRepository.countByStatus(PaymentStatus.SUCCEEDED);
        long failed = paymentRepository.countByStatus(PaymentStatus.FAILED);
        long dlqTotal = dlqAuditRepository.count();
        long dlqOpen = dlqAuditRepository.countByStatus(DlqStatus.OPEN);
        long replayed = dlqAuditRepository.countByStatus(DlqStatus.REPLAYED);
        return new PaymentMetricsResponse(
                succeeded + failed,
                succeeded,
                failed,
                dlqTotal,
                dlqOpen,
                replayed,
                duplicateEventsIgnored.get()
        );
    }

    private String serialize(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize JSON payload", ex);
        }
    }

    private void sleepQuietly(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
