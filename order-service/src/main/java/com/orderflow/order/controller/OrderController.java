package com.orderflow.order.controller;

import com.orderflow.order.dto.CreateOrderRequest;
import com.orderflow.order.dto.DashboardMetricsResponse;
import com.orderflow.order.dto.OrderResponse;
import com.orderflow.order.dto.OutboxStatusResponse;
import com.orderflow.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/orders")
    public ResponseEntity<OrderResponse> createOrder(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse response = orderService.createOrder(request, idempotencyKey);
        if (response.idempotentReplay()) {
            return ResponseEntity.ok()
                    .header("X-Idempotency-Replayed", "true")
                    .body(response);
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("X-Idempotency-Replayed", "false")
                .body(response);
    }

    @GetMapping("/orders")
    public ResponseEntity<List<OrderResponse>> listOrders() {
        return ResponseEntity.ok(orderService.listOrders());
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(orderService.getOrderById(id));
    }

    @PostMapping("/orders/{id}/cancel")
    public ResponseEntity<OrderResponse> cancelOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(orderService.cancelOrder(id));
    }

    @PostMapping("/orders/simulate-duplicate")
    public ResponseEntity<Map<String, Object>> simulateDuplicate(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        OrderResponse first = orderService.createOrder(request, idempotencyKey);
        OrderResponse second = orderService.createOrder(request, idempotencyKey);
        return ResponseEntity.ok(Map.of(
                "firstAttempt", first,
                "duplicateRetry", second,
                "sameOrderIdReturned", first.id().equals(second.id()),
                "duplicateBlocked", second.idempotentReplay()
        ));
    }

    @GetMapping("/outbox/status")
    public ResponseEntity<OutboxStatusResponse> outboxStatus() {
        return ResponseEntity.ok(orderService.getOutboxStatus());
    }

    @GetMapping("/orders/metrics")
    public ResponseEntity<DashboardMetricsResponse> dashboardMetrics() {
        return ResponseEntity.ok(orderService.getDashboardMetrics());
    }
}
