package com.kbagent.document;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DocumentMessagingConfiguration {

    public static final String EXCHANGE = "kbagent.document";
    public static final String QUEUE = "kbagent.document.process.v1";
    public static final String ROUTING_KEY = "document.process";

    @Bean
    DirectExchange documentExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue documentProcessQueue() {
        return new Queue(QUEUE, true);
    }

    @Bean
    Binding documentProcessBinding(Queue documentProcessQueue, DirectExchange documentExchange) {
        return BindingBuilder.bind(documentProcessQueue).to(documentExchange).with(ROUTING_KEY);
    }

    @Bean
    Jackson2JsonMessageConverter rabbitJsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
