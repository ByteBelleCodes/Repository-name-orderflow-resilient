package com.orderflow.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.orderflow.payment.domain.DlqAuditRecord;
import com.orderflow.payment.domain.FaultMode;
import com.orderflow.payment.domain.Payment;
import com.orderflow.payment.domain.ProcessedEvent;
import com.orderflow.payment.dto.OrderCreatedEvent;
import com.orderflow.payment.exception.PoisonMessageException;
import com.orderflow.payment.exception.TransientPaymentException;
import com.orderflow.payment.repository.DlqAuditRepository;
import com.orderflow.payment.repository.PaymentRepository;
import com.orderflow.payment.repository.ProcessedEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentProcessorServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @Mock
    private DlqAuditRepository dlqAuditRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    private FaultInjectionService faultInjectionService;
    private PaymentProcessorService service;

    @BeforeEach
    void setUp() {
        faultInjectionService = new FaultInjectionService();
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        service = new PaymentProcessorService(
                paymentRepository, processedEventRepository, dlqAuditRepository,
                faultInjectionService, rabbitTemplate, objectMapper,
                "orderflow.exchange", "payment.succeeded", "payment.failed"
        );
    }

    @Test
    void processesOrderAndPublishesSucceededEventInNormalMode() {
        OrderCreatedEvent event = sampleEvent();
        when(processedEventRepository.existsById(event.eventId())).thenReturn(false);

        service.processOrderCreated(event);

        verify(paymentRepository).save(any(Payment.class));
        verify(processedEventRepository).save(any(ProcessedEvent.class));
        verify(rabbitTemplate).send(eq("orderflow.exchange"), eq("payment.succeeded"), any(Message.class));
    }

    @Test
    void ignoresDuplicateEventIdempotently() {
        OrderCreatedEvent event = sampleEvent();
        when(processedEventRepository.existsById(event.eventId())).thenReturn(true);

        service.processOrderCreated(event);

        verifyNoInteractions(paymentRepository, rabbitTemplate);
        assertThat(service.getMetrics().duplicateEventsIgnored()).isEqualTo(1);
    }

    @Test
    void throwsTransientExceptionInTransientFailureMode() {
        faultInjectionService.setMode(FaultMode.TRANSIENT_FAILURE, 0);
        OrderCreatedEvent event = sampleEvent();
        when(processedEventRepository.existsById(event.eventId())).thenReturn(false);

        assertThatThrownBy(() -> service.processOrderCreated(event))
                .isInstanceOf(TransientPaymentException.class);
        verifyNoInteractions(paymentRepository);
    }

    @Test
    void recordsDlqAuditAndPublishesFailureInPoisonMode() {
        faultInjectionService.setMode(FaultMode.POISON_MESSAGE, 0);
        OrderCreatedEvent event = sampleEvent();
        when(processedEventRepository.existsById(event.eventId())).thenReturn(false);

        assertThatThrownBy(() -> service.processOrderCreated(event))
                .isInstanceOf(PoisonMessageException.class);
        verify(dlqAuditRepository).save(any(DlqAuditRecord.class));
        verify(rabbitTemplate).send(eq("orderflow.exchange"), eq("payment.failed"), any(Message.class));
    }

    private OrderCreatedEvent sampleEvent() {
        return new OrderCreatedEvent(
                UUID.randomUUID(), UUID.randomUUID(), "cust-7", "SKU-PRO",
                1, new BigDecimal("149.00"), "USD", "corr-xyz", Instant.now()
        );
    }
}
