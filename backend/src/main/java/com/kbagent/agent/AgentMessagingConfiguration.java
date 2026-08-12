package com.kbagent.agent;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentMessagingConfiguration {
    public static final String EXCHANGE = "kbagent.agent";
    public static final String QUEUE = "kbagent.agent.report.v1";
    public static final String ROUTING_KEY = "agent.report";
    @Bean DirectExchange agentExchange() { return new DirectExchange(EXCHANGE, true, false); }
    @Bean Queue agentReportQueue() { return QueueBuilder.durable(QUEUE).build(); }
    @Bean Binding agentReportBinding(Queue agentReportQueue, DirectExchange agentExchange) {
        return BindingBuilder.bind(agentReportQueue).to(agentExchange).with(ROUTING_KEY);
    }
}
