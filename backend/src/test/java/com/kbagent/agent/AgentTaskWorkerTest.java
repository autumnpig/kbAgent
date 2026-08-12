package com.kbagent.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.mockito.Mockito.*;

class AgentTaskWorkerTest {
    private final AgentTaskRepository repository=mock(AgentTaskRepository.class);
    private final AgentInputValidator validator=mock(AgentInputValidator.class);
    private final ReportAgentService reports=mock(ReportAgentService.class);
    private final ReportStorage storage=mock(ReportStorage.class);
    private final AgentTaskWorker worker=new AgentTaskWorker(repository,validator,reports,storage);

    @Test void ignoresDuplicateMessage(){when(repository.claim("task",1)).thenReturn(0);worker.process(new AgentProcessMessage("task",1));verifyNoInteractions(validator,reports,storage);}

    @Test void marksFailureWithoutThrowingToBroker()throws Exception{
        var input=new ObjectMapper().readTree("""
                {"platformName":"平台","inspectionDate":"2026-08-12","inspector":"甲","summary":"正常","issues":[]}
                """);
        var task=new AgentTask("task","owner","PLATFORM_INSPECTION_REPORT","kb",input,AgentTaskStatus.EXECUTING,5,"VALIDATING",1,"model","prompt","kb-v",null,null,null,Instant.now(),Instant.now(),null,Instant.now());
        when(repository.claim("task",1)).thenReturn(1);when(repository.findInternal("task")).thenReturn(java.util.Optional.of(task));when(reports.generate(task)).thenThrow(new IllegalStateException("render failed"));
        worker.process(new AgentProcessMessage("task",1));verify(repository).fail("task",1,"render failed");verifyNoInteractions(storage);
    }
}
