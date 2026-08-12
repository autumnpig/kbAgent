package com.kbagent.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.kbagent.rag.*;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.*;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;

@Service
public class ReportAgentService {
    private static final String QUERY="平台巡检、异常处置、风险监测和改进建议有哪些知识库要求？";
    private static final String SYSTEM="你是平台巡检报告助手。只能依据输入数据和参考资料生成一段简洁、客观的巡检结论，不得编造标准、数值或事实。";
    private final AgentInputValidator validator;private final RagRetrievalService retrieval;private final ChatModelClient model;
    public ReportAgentService(AgentInputValidator validator,RagRetrievalService retrieval,ChatModelClient model){this.validator=validator;this.retrieval=retrieval;this.model=model;}
    public byte[] generate(AgentTask task){
        validator.validate(task.input());
        java.util.List<RetrievedChunk> evidence=retrieval.retrieve(task.knowledgeBaseId(),QUERY);
        StringBuilder prompt=new StringBuilder("巡检输入：\n").append(task.input()).append("\n\n参考资料：\n");
        for(int i=0;i<evidence.size();i++)prompt.append('[').append(i+1).append("] ").append(evidence.get(i).fileName()).append("：").append(evidence.get(i).content()).append("\n");
        ChatModelResult result=model.generate(SYSTEM,prompt.toString());
        if(result==null||result.content()==null||result.content().isBlank())throw new IllegalStateException("模型返回空报告章节");
        try(XWPFDocument document=new XWPFDocument();ByteArrayOutputStream output=new ByteArrayOutputStream()){
            configureDocument(document);
            title(document,"平台巡检报告");
            paragraph(document,"平台名称："+text(task.input(),"platformName"));
            paragraph(document,"巡检日期："+text(task.input(),"inspectionDate"));
            paragraph(document,"巡检人员："+text(task.input(),"inspector"));
            heading(document,"一、总体情况"); paragraph(document,text(task.input(),"summary"));
            heading(document,"二、智能分析结论");paragraph(document,result.content().strip());
            heading(document,"三、问题与建议");
            JsonNode issues=task.input().get("issues");
            if(issues.isEmpty()) paragraph(document,"本次巡检未记录问题。");
            for(int i=0;i<issues.size();i++){
                JsonNode issue=issues.get(i); heading2(document,(i+1)+". "+text(issue,"title"));
                paragraph(document,"风险等级："+text(issue,"severity")); paragraph(document,"问题描述："+text(issue,"description"));
                paragraph(document,"处置建议："+text(issue,"recommendation"));
            }
            heading(document,"四、知识依据快照");
            if(evidence.isEmpty())paragraph(document,"本次未召回知识库片段，分析仅基于结构化巡检输入。");
            for(int i=0;i<evidence.size();i++){RetrievedChunk chunk=evidence.get(i);paragraph(document,"["+(i+1)+"] "+chunk.fileName()+" / chunk "+chunk.chunkIndex()+" / score "+String.format(java.util.Locale.ROOT,"%.4f",chunk.score())+"\n"+chunk.content());}
            heading(document,"五、生成记录");
            paragraph(document,"任务编号："+task.id()); paragraph(document,"模型："+task.model());
            paragraph(document,"Prompt 版本："+task.promptVersion()); paragraph(document,"知识库版本："+task.knowledgeBaseVersion());
            document.write(output); return output.toByteArray();
        }catch(Exception exception){throw new IllegalStateException("DOCX 报告生成失败",exception);}
    }
    private String text(JsonNode node,String field){return node.path(field).asText().strip();}
    private void title(XWPFDocument d,String t){XWPFParagraph p=d.createParagraph();p.setAlignment(ParagraphAlignment.CENTER);XWPFRun r=p.createRun();r.setText(t);r.setBold(true);r.setFontSize(20);}
    private void heading(XWPFDocument d,String t){XWPFParagraph p=d.createParagraph();XWPFRun r=p.createRun();r.setText(t);r.setBold(true);r.setFontSize(15);}
    private void heading2(XWPFDocument d,String t){XWPFParagraph p=d.createParagraph();XWPFRun r=p.createRun();r.setText(t);r.setBold(true);r.setFontSize(12);}
    private void paragraph(XWPFDocument d,String t){XWPFParagraph p=d.createParagraph();p.setSpacingAfter(120);p.createRun().setText(t);}
    private void configureDocument(XWPFDocument document) {
        // standard_business_brief preset: Letter portrait with one-inch margins.
        var body = document.getDocument().getBody();
        var section = body.isSetSectPr() ? body.getSectPr() : body.addNewSectPr();
        var size = section.isSetPgSz() ? section.getPgSz() : section.addNewPgSz();
        size.setW(BigInteger.valueOf(12240)); size.setH(BigInteger.valueOf(15840));
        var margin = section.isSetPgMar() ? section.getPgMar() : section.addNewPgMar();
        margin.setTop(BigInteger.valueOf(1440)); margin.setRight(BigInteger.valueOf(1440));
        margin.setBottom(BigInteger.valueOf(1440)); margin.setLeft(BigInteger.valueOf(1440));
        margin.setHeader(BigInteger.valueOf(708)); margin.setFooter(BigInteger.valueOf(708));
    }
}
