package com.orderflow.order.service;

import com.orderflow.order.config.CorrelationIdFilter;
import com.orderflow.order.dto.PaymentResultEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
public class PaymentResultListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentResultListener.class);
    private final OrderService orderService;

    public PaymentResultListener(OrderService orderService) {
        this.orderService = orderService;
    }

    @RabbitListener(queues = "${orderflow.messaging.payment-result-queue}")
    public void onPaymentResult(PaymentResultEvent event,
                                @Header(value = CorrelationIdFilter.HEADER_NAME, required = false) String correlationId) {
        String traceCorr = correlationId != null ? correlationId : event.correlationId();
        if (traceCorr != null) {
            MDC.put(CorrelationIdFilter.MDC_KEY, traceCorr);
        }
        try {
            log.info("Received payment result event: orderId={} status={}", event.orderId(), event.status());
            orderService.applyPaymentResult(event);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }
}
