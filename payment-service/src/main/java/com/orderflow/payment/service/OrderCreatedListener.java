package com.orderflow.payment.service;

import com.orderflow.payment.config.CorrelationIdFilter;
import com.orderflow.payment.dto.OrderCreatedEvent;
import com.orderflow.payment.exception.PoisonMessageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
public class OrderCreatedListener {

    private static final Logger log = LoggerFactory.getLogger(OrderCreatedListener.class);

    private final PaymentProcessorService processorService;

    public OrderCreatedListener(PaymentProcessorService processorService) {
        this.processorService = processorService;
    }

    @RabbitListener(queues = "${orderflow.messaging.order-created-queue}")
    public void onOrderCreated(OrderCreatedEvent event,
                               @Header(value = CorrelationIdFilter.HEADER_NAME, required = false) String correlationId) {
        String traceCorr = correlationId != null ? correlationId : event.correlationId();
        if (traceCorr != null) {
            MDC.put(CorrelationIdFilter.MDC_KEY, traceCorr);
        }
        try {
            log.info("Consuming order.created event: eventId={} orderId={}", event.eventId(), event.orderId());
            processorService.processOrderCreated(event);
        } catch (PoisonMessageException ex) {
            log.error("Rejecting poison message directly to DLQ without retry: orderId={}", event.orderId());
            throw new AmqpRejectAndDontRequeueException(ex.getMessage(), ex);
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }
}
