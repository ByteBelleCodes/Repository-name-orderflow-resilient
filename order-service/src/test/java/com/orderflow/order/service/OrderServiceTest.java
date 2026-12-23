package com.orderflow.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.orderflow.order.domain.Order;
import com.orderflow.order.domain.OrderStatus;
import com.orderflow.order.domain.OutboxEvent;
import com.orderflow.order.dto.CreateOrderRequest;
import com.orderflow.order.dto.OrderResponse;
import com.orderflow.order.dto.PaymentResultEvent;
import com.orderflow.order.exception.InvalidOrderStateException;
import com.orderflow.order.repository.OrderRepository;
import com.orderflow.order.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private RateLimiterService rateLimiterService;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        orderService = new OrderService(
                orderRepository, outboxEventRepository, idempotencyService, rateLimiterService, objectMapper
        );
    }

    @Test
    void createOrderPersistsOrderOutboxEventAndIdempotencyKey() {
        CreateOrderRequest req = new CreateOrderRequest("cust-42", "SKU-MECH-KB", 2, new BigDecimal("199.98"), "USD");
        when(idempotencyService.findExistingResponse("idem-1")).thenReturn(Optional.empty());
        when(orderRepository.saveAndFlush(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(outboxEventRepository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse response = orderService.createOrder(req, "idem-1");

        assertThat(response.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(response.idempotentReplay()).isFalse();
        assertThat(response.customerId()).isEqualTo("cust-42");

        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(outboxCaptor.capture());
        assertThat(outboxCaptor.getValue().getEventType()).isEqualTo("order.created");
        assertThat(outboxCaptor.getValue().getStatus()).isEqualTo(OutboxEvent.STATUS_PENDING);
        assertThat(outboxCaptor.getValue().getAggregateId()).isEqualTo(response.id());

        verify(idempotencyService).persistKey(eq("idem-1"), eq(response.id()), any(OrderResponse.class), eq(201));
    }

    @Test
    void createOrderReturnsCachedResponseOnDuplicateIdempotencyKey() {
        UUID existingId = UUID.randomUUID();
        OrderResponse cached = new OrderResponse(
                existingId, "cust-42", "SKU-MECH-KB", 1, new BigDecimal("99.99"),
                "USD", OrderStatus.CONFIRMED, null, "corr-1", "idem-dup",
                Instant.now(), Instant.now(), true
        );
        when(idempotencyService.findExistingResponse("idem-dup")).thenReturn(Optional.of(cached));

        CreateOrderRequest req = new CreateOrderRequest("cust-42", "SKU-MECH-KB", 1, new BigDecimal("99.99"), "USD");
        OrderResponse response = orderService.createOrder(req, "idem-dup");

        assertThat(response.id()).isEqualTo(existingId);
        assertThat(response.idempotentReplay()).isTrue();
        verify(orderRepository, never()).saveAndFlush(any());
        verify(outboxEventRepository, never()).save(any());
    }

    @Test
    void cancelOrderThrowsWhenAlreadyConfirmed() {
        Order order = new Order(UUID.randomUUID(), "cust-1", "SKU-1", 1,
                new BigDecimal("10.00"), "USD", "corr-1", "idem-2");
        order.confirm();
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.cancelOrder(order.getId()))
                .isInstanceOf(InvalidOrderStateException.class)
                .hasMessageContaining("CONFIRMED");
    }

    @Test
    void applyPaymentResultTransitionsPendingToConfirmed() {
        Order order = new Order(UUID.randomUUID(), "cust-1", "SKU-1", 1,
                new BigDecimal("50.00"), "USD", "corr-1", "idem-3");
        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));

        PaymentResultEvent event = new PaymentResultEvent(
                UUID.randomUUID(), order.getId(), UUID.randomUUID(),
                "SUCCEEDED", null, "corr-1", Instant.now()
        );
        orderService.applyPaymentResult(event);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(orderRepository).save(order);
    }
}
