package com.orderflow.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderflow.order.config.CorrelationIdFilter;
import com.orderflow.order.domain.Order;
import com.orderflow.order.domain.OrderStatus;
import com.orderflow.order.domain.OutboxEvent;
import com.orderflow.order.dto.*;
import com.orderflow.order.exception.InvalidOrderStateException;
import com.orderflow.order.exception.OrderNotFoundException;
import com.orderflow.order.repository.OrderRepository;
import com.orderflow.order.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final IdempotencyService idempotencyService;
    private final RateLimiterService rateLimiterService;
    private final ObjectMapper objectMapper;

    public OrderService(OrderRepository orderRepository,
                        OutboxEventRepository outboxEventRepository,
                        IdempotencyService idempotencyService,
                        RateLimiterService rateLimiterService,
                        ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.idempotencyService = idempotencyService;
        this.rateLimiterService = rateLimiterService;
        this.objectMapper = objectMapper;
    }

    /**
     * Atomically creates the Order, writes the OutboxEvent, and stores the IdempotencyKeyRecord
     * inside a single PostgreSQL transaction (prevents dual-write anomalies).
     */
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }

        Optional<OrderResponse> existing = idempotencyService.findExistingResponse(idempotencyKey);
        if (existing.isPresent()) {
            return existing.get();
        }

        String correlationId = Optional.ofNullable(MDC.get(CorrelationIdFilter.MDC_KEY))
                .orElseGet(() -> UUID.randomUUID().toString());
        UUID orderId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();

        Order order = new Order(
                orderId,
                request.customerId(),
                request.productSku(),
                request.quantity(),
                request.amount(),
                request.currency(),
                correlationId,
                idempotencyKey
        );

        try {
            orderRepository.saveAndFlush(order);
        } catch (DataIntegrityViolationException ex) {
            log.info("Concurrent duplicate caught by DB UNIQUE constraint for idempotencyKey={}", idempotencyKey);
            return idempotencyService.findExistingResponse(idempotencyKey)
                    .orElseThrow(() -> ex);
        }

        OrderCreatedEvent event = new OrderCreatedEvent(
                eventId,
                order.getId(),
                order.getCustomerId(),
                order.getProductSku(),
                order.getQuantity(),
                order.getAmount(),
                order.getCurrency(),
                correlationId,
                Instant.now()
        );

        String eventPayload = serialize(event);
        OutboxEvent outboxEvent = new OutboxEvent(
                eventId,
                "Order",
                order.getId(),
                "order.created",
                eventPayload,
                correlationId
        );
        outboxEventRepository.save(outboxEvent);

        OrderResponse response = OrderResponse.from(order, false);
        idempotencyService.persistKey(idempotencyKey, order.getId(), response, HttpStatus.CREATED.value());

        log.info("Order created atomically with outbox event: orderId={} eventId={} amount={} {}",
                order.getId(), eventId, order.getAmount(), order.getCurrency());
        return response;
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> listOrders() {
        return orderRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(order -> OrderResponse.from(order, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(UUID id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new OrderNotFoundException(id));
        return OrderResponse.from(order, false);
    }

    @Transactional
    public OrderResponse cancelOrder(UUID id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new OrderNotFoundException(id));
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new InvalidOrderStateException(
                    "Only PENDING orders can be cancelled. Current status: " + order.getStatus());
        }
        order.cancel();
        orderRepository.save(order);
        log.info("Order cancelled: orderId={}", id);
        return OrderResponse.from(order, false);
    }

    @Transactional
    public void applyPaymentResult(PaymentResultEvent event) {
        Order order = orderRepository.findById(event.orderId()).orElse(null);
        if (order == null) {
            log.warn("Received payment result for unknown orderId={}", event.orderId());
            return;
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            log.info("Ignoring payment result for cancelled orderId={}", order.getId());
            return;
        }
        if ("SUCCEEDED".equalsIgnoreCase(event.status())) {
            order.confirm();
            log.info("Saga CONFIRMED: orderId={} paymentId={}", order.getId(), event.paymentId());
        } else {
            order.fail(event.failureReason() == null ? "Payment failed" : event.failureReason());
            log.warn("Saga FAILED: orderId={} reason={}", order.getId(), order.getFailureReason());
        }
        orderRepository.save(order);
    }

    @Transactional(readOnly = true)
    public OutboxStatusResponse getOutboxStatus() {
        long pending = outboxEventRepository.countByStatus(OutboxEvent.STATUS_PENDING);
        long published = outboxEventRepository.countByStatus(OutboxEvent.STATUS_PUBLISHED);
        long failed = outboxEventRepository.countByStatus(OutboxEvent.STATUS_FAILED);
        List<OutboxStatusResponse.OutboxEventItem> recent = outboxEventRepository
                .findTop20ByOrderByCreatedAtDesc()
                .stream()
                .map(OutboxStatusResponse.OutboxEventItem::from)
                .toList();
        return new OutboxStatusResponse(pending + published + failed, pending, published, failed, recent);
    }

    @Transactional(readOnly = true)
    public DashboardMetricsResponse getDashboardMetrics() {
        long pending = orderRepository.countByStatus(OrderStatus.PENDING);
        long confirmed = orderRepository.countByStatus(OrderStatus.CONFIRMED);
        long failed = orderRepository.countByStatus(OrderStatus.FAILED);
        long cancelled = orderRepository.countByStatus(OrderStatus.CANCELLED);
        long total = pending + confirmed + failed + cancelled;
        long outboxPending = outboxEventRepository.countByStatus(OutboxEvent.STATUS_PENDING);

        return new DashboardMetricsResponse(
                total,
                pending,
                confirmed,
                failed,
                cancelled,
                outboxPending,
                idempotencyService.getDuplicatesBlocked(),
                rateLimiterService.getRateLimitedCount()
        );
    }

    private String serialize(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize event payload", ex);
        }
    }
}
