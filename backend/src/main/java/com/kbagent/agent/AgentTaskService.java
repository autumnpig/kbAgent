package com.kbagent.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kbagent.common.error.BusinessException;
import com.kbagent.knowledge.KnowledgeBaseRecord;
import com.kbagent.knowledge.KnowledgeBaseService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.kbagent.rag.ChatModelClient;

@Service
public class AgentTaskService {
    public static final String TYPE="PLATFORM_INSPECTION_REPORT";
    private final AgentTaskRepository repository;private final AgentInputValidator validator;private final KnowledgeBaseService knowledgeBases;
    private final ReportStorage storage;private final ObjectMapper mapper;private final TransactionTemplate transactions;private final String model;private final String prompt;
    public AgentTaskService(AgentTaskRepository repository,AgentInputValidator validator,KnowledgeBaseService knowledgeBases,ReportStorage storage,
                            ObjectMapper mapper,TransactionTemplate transactions,ChatModelClient chatModel,
                            @Value("${kbagent.agent.prompt-version:report-v1}")String prompt){this.repository=repository;this.validator=validator;this.knowledgeBases=knowledgeBases;this.storage=storage;this.mapper=mapper;this.transactions=transactions;this.model=chatModel.model();this.prompt=prompt;}
    public JsonNode schema(){try(InputStream stream=getClass().getResourceAsStream("/agent/report-agent-schema.json")){if(stream==null)throw new IllegalStateException("Agent schema missing");return mapper.readTree(stream);}catch(Exception e){throw new IllegalStateException("Agent schema unavailable",e);}}
    public AgentTask create(String owner,CreateAgentTaskRequest request){validateOwner(owner);validateInput(request.input());KnowledgeBaseRecord kb=knowledgeBases.get(request.knowledgeBaseId());
        String client=normalize(request.clientRequestId());if(client!=null){var old=repository.findByRequest(owner,client);if(old.isPresent())return sameRequest(old.get(),request.knowledgeBaseId(),request.input());}
        String id=UUID.randomUUID().toString();String kbVersion=repository.knowledgeBaseVersion(kb.id());try{transactions.executeWithoutResult(s->repository.insert(id,owner,kb.id(),client,request.input(),1,model,prompt,kbVersion,null));}
        catch(DataIntegrityViolationException e){if(client!=null)return repository.findByRequest(owner,client).map(old->sameRequest(old,request.knowledgeBaseId(),request.input())).orElseThrow(()->e);throw e;}return get(owner,id);}
    public AgentTask retry(String owner,String id,String clientRequestId){AgentTask source=get(owner,id);if(source.status()!=AgentTaskStatus.FAILED)throw new BusinessException(HttpStatus.CONFLICT,40951,"只有失败任务可以重试");
        return createRetry(owner,source,normalize(clientRequestId));}
    private AgentTask createRetry(String owner,AgentTask source,String client){if(client!=null){var old=repository.findByRequest(owner,client);if(old.isPresent())return old.get();}
        String id=UUID.randomUUID().toString();try{transactions.executeWithoutResult(s->repository.insert(id,owner,source.knowledgeBaseId(),client,source.input(),1,source.model(),source.promptVersion(),source.knowledgeBaseVersion(),source.id()));}
        catch(DataIntegrityViolationException e){if(client!=null)return repository.findByRequest(owner,client).map(old->sameRetry(old,source)).orElseThrow(()->e);throw e;}return get(owner,id);}
    public AgentTask get(String owner,String id){validateOwner(owner);return repository.find(id,owner).orElseThrow(()->new BusinessException(HttpStatus.NOT_FOUND,40450,"Agent 任务不存在"));}
    public List<AgentTask> list(String owner){validateOwner(owner);return repository.list(owner);}
    public AgentDownload download(String owner,String id){AgentTask task=get(owner,id);if(task.status()!=AgentTaskStatus.DONE)throw new BusinessException(HttpStatus.CONFLICT,40952,"任务尚未完成");
        String key=repository.resultKey(id,owner);if(key==null)throw new BusinessException(HttpStatus.NOT_FOUND,40451,"报告文件不存在");Instant expires=Instant.now().plus(storage.expiry());return new AgentDownload(task.resultFileName(),storage.presigned(key),expires);}
    private void validateOwner(String owner){if(owner==null||owner.isBlank()||owner.length()>100)throw new BusinessException(HttpStatus.BAD_REQUEST,40050,"X-Owner-Id 不合法");}
    private void validateInput(JsonNode input){try{validator.validate(input);}catch(IllegalArgumentException exception){throw new BusinessException(HttpStatus.BAD_REQUEST,40051,exception.getMessage());}}
    private AgentTask sameRequest(AgentTask old,String knowledgeBaseId,JsonNode input){
        if(old.knowledgeBaseId().equals(knowledgeBaseId)&&old.input().equals(input))return old;
        throw new BusinessException(HttpStatus.CONFLICT,40953,"clientRequestId 已用于不同的任务参数");
    }
    private AgentTask sameRetry(AgentTask old,AgentTask source){
        if(source.id().equals(old.retryOfTaskId())&&source.knowledgeBaseId().equals(old.knowledgeBaseId())&&source.input().equals(old.input()))return old;
        throw new BusinessException(HttpStatus.CONFLICT,40954,"Idempotency-Key 已用于不同的重试任务");
    }
    private String normalize(String value){return value==null||value.isBlank()?null:value.strip();}
}
