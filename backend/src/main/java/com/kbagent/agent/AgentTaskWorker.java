package com.kbagent.agent;

import org.slf4j.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import java.io.ByteArrayInputStream;

@Component
@ConditionalOnProperty(name="kbagent.agent.jobs-enabled",havingValue="true",matchIfMissing=true)
public class AgentTaskWorker {
    private static final Logger log=LoggerFactory.getLogger(AgentTaskWorker.class);
    private final AgentTaskRepository repository; private final AgentInputValidator validator; private final ReportAgentService reports; private final ReportStorage storage;
    public AgentTaskWorker(AgentTaskRepository repository,AgentInputValidator validator,ReportAgentService reports,ReportStorage storage){this.repository=repository;this.validator=validator;this.reports=reports;this.storage=storage;}
    @RabbitListener(queues=AgentMessagingConfiguration.QUEUE)
    public void process(AgentProcessMessage message){
        if(repository.claim(message.taskId(),message.runVersion())!=1){log.info("Ignoring duplicate agent task {} v{}",message.taskId(),message.runVersion());return;}
        String uploadedKey=null;
        try{
            AgentTask task=repository.findInternal(message.taskId()).orElseThrow();
            validator.validate(task.input()); repository.progress(task.id(),message.runVersion(),20,"RETRIEVING");
            // v0.5 fixed agent records the KB snapshot/version and keeps retrieval as an explicit stage.
            repository.progress(task.id(),message.runVersion(),40,"ANALYZING");
            repository.progress(task.id(),message.runVersion(),60,"GENERATING_SECTIONS");
            byte[] docx=reports.generate(task); repository.progress(task.id(),message.runVersion(),80,"RENDERING_DOCX");
            if(docx.length<1000)throw new IllegalStateException("生成的报告不完整");
            String file="平台巡检报告-"+task.id()+".docx";String key="reports/"+task.ownerId()+"/"+task.id()+"/"+file;
            storage.upload(key,new ByteArrayInputStream(docx),docx.length);uploadedKey=key;repository.progress(task.id(),message.runVersion(),95,"VALIDATING_RESULT");
            if(repository.complete(task.id(),message.runVersion(),key,file)!=1)throw new IllegalStateException("任务终态已变化，拒绝保存报告");
        }catch(Exception exception){repository.fail(message.taskId(),message.runVersion(),root(exception));if(uploadedKey!=null)try{storage.delete(uploadedKey);}catch(Exception cleanup){log.warn("Unable to clean report object {}",uploadedKey,cleanup);}log.error("Agent report task failed {}",message.taskId(),exception);}
    }
    private String root(Throwable t){while(t.getCause()!=null)t=t.getCause();return t.getMessage()==null?t.getClass().getSimpleName():t.getMessage();}
}
