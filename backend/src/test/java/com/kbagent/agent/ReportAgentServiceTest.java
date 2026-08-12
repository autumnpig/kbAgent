package com.kbagent.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import com.kbagent.rag.*;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportAgentServiceTest {
    @Test void generatesReadableDocxWithTraceMetadata()throws Exception{
        var input=new ObjectMapper().readTree("""
                {"platformName":"公开演示平台","inspectionDate":"2026-08-12","inspector":"测试员","summary":"总体稳定","issues":[{"title":"告警延迟","severity":"MEDIUM","description":"延迟偏高","recommendation":"检查队列"}]}
                """);
        var task=new AgentTask("task-1","owner","PLATFORM_INSPECTION_REPORT","kb",input,AgentTaskStatus.EXECUTING,50,"GENERATING",1,"model-1","prompt-1","kb-v1",null,null,null,Instant.now(),Instant.now(),null,Instant.now());
        RagRetrievalService retrieval=mock(RagRetrievalService.class);ChatModelClient model=mock(ChatModelClient.class);
        when(retrieval.retrieve("kb", "平台巡检、异常处置、风险监测和改进建议有哪些知识库要求？")).thenReturn(java.util.List.of(
                new RetrievedChunk("chunk","doc","巡检依据.docx",2,0,"异常应及时记录。",0.9)));
        when(model.generate(anyString(),anyString())).thenReturn(new ChatModelResult("建议持续监测并闭环处置。[1]"));
        byte[] bytes=new ReportAgentService(new AgentInputValidator(),retrieval,model).generate(task);assertTrue(bytes.length>1000);
        try(var document=new XWPFDocument(new ByteArrayInputStream(bytes))){String text=document.getParagraphs().stream().map(p->p.getText()).reduce("",String::concat);
            assertNotNull(document.getDocument().getBody().getSectPr());assertNotNull(document.getDocument().getBody().getSectPr().getPgSz());
            assertTrue(text.contains("公开演示平台"));assertTrue(text.contains("告警延迟"));assertTrue(text.contains("建议持续监测"));assertTrue(text.contains("异常应及时记录"));assertTrue(text.contains("model-1"));assertTrue(text.contains("prompt-1"));assertTrue(text.contains("kb-v1"));}
        verify(retrieval).retrieve(eq("kb"),anyString());verify(model).generate(anyString(),contains("异常应及时记录"));
    }

    @Test void propagatesModelFailure()throws Exception{var input=new ObjectMapper().readTree("""
            {"platformName":"平台","inspectionDate":"2026-08-12","inspector":"甲","summary":"正常","issues":[]}
            """);var task=new AgentTask("task","owner","PLATFORM_INSPECTION_REPORT","kb",input,AgentTaskStatus.EXECUTING,50,"GENERATING",1,"model","prompt","kb-v",null,null,null,Instant.now(),Instant.now(),null,Instant.now());
        RagRetrievalService retrieval=mock(RagRetrievalService.class);ChatModelClient model=mock(ChatModelClient.class);when(retrieval.retrieve(anyString(),anyString())).thenReturn(java.util.List.of());when(model.generate(anyString(),anyString())).thenThrow(new IllegalStateException("model down"));
        assertThrows(IllegalStateException.class,()->new ReportAgentService(new AgentInputValidator(),retrieval,model).generate(task));}
}
