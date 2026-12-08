/*
 * Copyright (c) 2023-present Plane Software, Inc. and contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 * See the LICENSE file for details.
 */
package so.plane.worker.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Declares Plane's RabbitMQ topic exchange, domain queues, and dead-letter queue replacing Celery
 * routing.
 */
@Configuration
public class RabbitMqTopologyConfig {

    public static final String EVENTS_EXCHANGE = "plane.events";
    public static final String WEBHOOKS_QUEUE = "plane.webhooks";
    public static final String EMAILS_QUEUE = "plane.emails";
    public static final String EXPORTS_QUEUE = "plane.exports";
    public static final String DLQ_QUEUE = "plane.dlq";

    @Bean
    public TopicExchange planeEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public Queue webhooksQueue() {
        return QueueBuilder.durable(WEBHOOKS_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", DLQ_QUEUE)
                .build();
    }

    @Bean
    public Queue emailsQueue() {
        return QueueBuilder.durable(EMAILS_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", DLQ_QUEUE)
                .build();
    }

    @Bean
    public Queue exportsQueue() {
        return QueueBuilder.durable(EXPORTS_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", DLQ_QUEUE)
                .build();
    }

    @Bean
    public Queue dlqQueue() {
        return QueueBuilder.durable(DLQ_QUEUE).build();
    }

    @Bean
    public Binding webhooksBinding(Queue webhooksQueue, TopicExchange planeEventsExchange) {
        return BindingBuilder.bind(webhooksQueue).to(planeEventsExchange).with("webhook.#");
    }

    @Bean
    public Binding emailsBinding(Queue emailsQueue, TopicExchange planeEventsExchange) {
        return BindingBuilder.bind(emailsQueue).to(planeEventsExchange).with("email.#");
    }

    @Bean
    public Binding exportsBinding(Queue exportsQueue, TopicExchange planeEventsExchange) {
        return BindingBuilder.bind(exportsQueue).to(planeEventsExchange).with("export.#");
    }

    @Bean
    public Jackson2JsonMessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
