package com.orderflow.payment.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    @Value("${orderflow.messaging.exchange}")
    private String exchangeName;

    @Value("${orderflow.messaging.dlx}")
    private String dlxName;

    @Value("${orderflow.messaging.order-created-queue}")
    private String orderCreatedQueue;

    @Value("${orderflow.messaging.order-created-routing-key}")
    private String orderCreatedRoutingKey;

    @Value("${orderflow.messaging.order-created-dlq}")
    private String orderCreatedDlq;

    @Value("${orderflow.messaging.payment-result-queue}")
    private String paymentResultQueue;

    @Value("${orderflow.messaging.payment-succeeded-routing-key}")
    private String paymentSucceededRoutingKey;

    @Value("${orderflow.messaging.payment-failed-routing-key}")
    private String paymentFailedRoutingKey;

    @Bean
    public TopicExchange orderflowExchange() {
        return ExchangeBuilder.topicExchange(exchangeName).durable(true).build();
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(dlxName).durable(true).build();
    }

    @Bean
    public Queue orderCreatedQueue() {
        return QueueBuilder.durable(orderCreatedQueue)
                .withArgument("x-dead-letter-exchange", dlxName)
                .withArgument("x-dead-letter-routing-key", orderCreatedDlq)
                .build();
    }

    @Bean
    public Queue orderCreatedDlq() {
        return QueueBuilder.durable(orderCreatedDlq).build();
    }

    @Bean
    public Queue paymentResultQueue() {
        return QueueBuilder.durable(paymentResultQueue).build();
    }

    @Bean
    public Binding orderCreatedBinding(Queue orderCreatedQueue, TopicExchange orderflowExchange) {
        return BindingBuilder.bind(orderCreatedQueue).to(orderflowExchange).with(orderCreatedRoutingKey);
    }

    @Bean
    public Binding orderCreatedDlqBinding(Queue orderCreatedDlq, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(orderCreatedDlq).to(deadLetterExchange).with(orderCreatedDlq.getName());
    }

    @Bean
    public Binding paymentSucceededBinding(Queue paymentResultQueue, TopicExchange orderflowExchange) {
        return BindingBuilder.bind(paymentResultQueue).to(orderflowExchange).with(paymentSucceededRoutingKey);
    }

    @Bean
    public Binding paymentFailedBinding(Queue paymentResultQueue, TopicExchange orderflowExchange) {
        return BindingBuilder.bind(paymentResultQueue).to(orderflowExchange).with(paymentFailedRoutingKey);
    }

    @Bean
    public MessageConverter jacksonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        template.setMandatory(true);
        return template;
    }
}
