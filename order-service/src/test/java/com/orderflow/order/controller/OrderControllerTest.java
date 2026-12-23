package com.orderflow.order.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderflow.order.domain.OrderStatus;
import com.orderflow.order.dto.CreateOrderRequest;
import com.orderflow.order.dto.OrderResponse;
import com.orderflow.order.service.OrderService;
import com.orderflow.order.service.RateLimiterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private OrderService orderService;

    @MockBean
    private RateLimiterService rateLimiterService;

    @Test
    void createOrderReturns201WhenAllowed() throws Exception {
        when(rateLimiterService.checkLimit(anyString()))
                .thenReturn(new RateLimiterService.RateLimitResult(true, 10, 9, 1700000010L, 0));

        UUID id = UUID.randomUUID();
        OrderResponse response = new OrderResponse(
                id, "cust-1", "SKU-ABC", 1, new BigDecimal("49.99"),
                "USD", OrderStatus.PENDING, null, "corr-1", "idem-100",
                Instant.now(), Instant.now(), false
        );
        when(orderService.createOrder(any(CreateOrderRequest.class), eq("idem-100"))).thenReturn(response);

        CreateOrderRequest req = new CreateOrderRequest("cust-1", "SKU-ABC", 1, new BigDecimal("49.99"), "USD");

        mockMvc.perform(post("/api/orders")
                        .header("Idempotency-Key", "idem-100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-RateLimit-Limit", "10"))
                .andExpect(header().string("X-RateLimit-Remaining", "9"))
                .andExpect(header().string("X-Idempotency-Replayed", "false"))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void createOrderReturns429WhenRateLimitExceeded() throws Exception {
        when(rateLimiterService.checkLimit(anyString()))
                .thenReturn(new RateLimiterService.RateLimitResult(false, 10, 0, 1700000010L, 10));

        CreateOrderRequest req = new CreateOrderRequest("cust-1", "SKU-ABC", 1, new BigDecimal("49.99"), "USD");

        mockMvc.perform(post("/api/orders")
                        .header("Idempotency-Key", "idem-101")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(header().string("Retry-After", "10"));
    }
}
