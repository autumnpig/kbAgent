package com.kbagent.agent;

import org.slf4j.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Instant;

@Component
@ConditionalOnProperty(name="kbagent.agent.jobs-enabled",havingValue="true",matchIfMissing=true)
public class AgentJobDispatcher {
    private static final Logger log=LoggerFactory.getLogger(AgentJobDispatcher.class);private final AgentTaskRepository repository;private final RabbitTemplate rabbit;
    public AgentJobDispatcher(AgentTaskRepository repository,RabbitTemplate rabbit){this.repository=repository;this.rabbit=rabbit;}
    @Scheduled(fixedDelayString="${kbagent.agent.dispatch-interval:2000}") public void dispatch(){for(AgentTaskJob job:repository.pendingJobs(20)){try{
        rabbit.convertAndSend(AgentMessagingConfiguration.EXCHANGE,AgentMessagingConfiguration.ROUTING_KEY,new AgentProcessMessage(job.taskId(),job.runVersion()));repository.dispatched(job.id());
    }catch(RuntimeException e){int attempts=job.attempts()+1;if(attempts>=5){repository.failJob(job.id(),root(e));repository.failPendingTask(job.taskId(),job.runVersion(),"任务消息投递失败");}else repository.reschedule(job.id(),attempts,root(e),Instant.now().plusSeconds(Math.min(60,1L<<attempts)));log.warn("Agent job dispatch failed {}",job.id(),e);}}}
    private String root(Throwable t){while(t.getCause()!=null)t=t.getCause();return t.getMessage()==null?t.getClass().getSimpleName():t.getMessage();}
}
