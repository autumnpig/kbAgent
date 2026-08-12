package com.kbagent.rag;

import com.kbagent.knowledge.KnowledgeBaseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RagServiceTest {

    private RagRepository repository;
    private RagRetrievalService retrieval;
    private ChatModelClient model;
    private EvidencePolicy evidencePolicy;
    private RagService service;

    @BeforeEach
    void setUp() {
        repository = mock(RagRepository.class);
        retrieval = mock(RagRetrievalService.class);
        model = mock(ChatModelClient.class);
        evidencePolicy = mock(EvidencePolicy.class);
        TransactionTemplate transactions = mock(TransactionTemplate.class);
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(mock(TransactionStatus.class));
            return null;
        }).when(transactions).executeWithoutResult(any());
        service = new RagService(repository, mock(KnowledgeBaseService.class), retrieval, model, evidencePolicy,
                transactions, 0.5, 24000);
        when(repository.findSession("session-1")).thenReturn(java.util.Optional.of(
                new ChatSession("session-1", "kb-1", "测试", Instant.now(), Instant.now())));
    }

    @Test
    void refusesDeterministicallyWithoutCallingModelWhenEvidenceIsWeak() {
        when(model.model()).thenReturn("test-model");
        when(retrieval.retrieve("kb-1", "问题")).thenReturn(List.of(
                new RetrievedChunk("chunk-1", "doc-1", "资料.pdf", 2, 0, "不相关", 0.49)));
        stubPersistedMessages(true, RagService.INSUFFICIENT_EVIDENCE, List.of());

        QuestionAnswer answer = service.ask("session-1", new AskQuestionRequest("问题", null));

        assertThat(answer.refused()).isTrue();
        assertThat(answer.assistantMessage().content()).isEqualTo(RagService.INSUFFICIENT_EVIDENCE);
        verify(model, never()).generate(anyString(), anyString());
        verify(repository).completeAssistant(anyString(), anyString(), anyBoolean(), isNull(), anyList());
    }

    @Test
    void generatesAnswerAndPersistsServerGeneratedCitation() {
        RetrievedChunk chunk = new RetrievedChunk("chunk-1", "doc-1", "规范.pdf", 3, 7, "监测要求原文", 0.91);
        when(retrieval.retrieve("kb-1", "如何监测？")).thenReturn(List.of(chunk));
        when(model.generate(anyString(), anyString())).thenReturn(new ChatModelResult("应按规范监测。[1]"));
        when(model.model()).thenReturn("test-model");
        Citation citation = chunk.toCitation();
        stubPersistedMessages(false, "应按规范监测。[1]", List.of(citation));

        QuestionAnswer answer = service.ask("session-1", new AskQuestionRequest("如何监测？", "request-1"));

        assertThat(answer.assistantMessage().citations()).containsExactly(citation);
        verify(repository).completeAssistant(anyString(), anyString(), anyBoolean(), anyString(), anyList());
    }

    @Test
    void mapsChatTimeoutToStableGatewayTimeoutAndMarksMessageFailed() {
        RetrievedChunk chunk = new RetrievedChunk("chunk-1", "doc-1", "规范.pdf", 3, 7, "监测要求原文", 0.91);
        when(retrieval.retrieve("kb-1", "如何监测？")).thenReturn(List.of(chunk));
        when(model.model()).thenReturn("test-model");
        when(model.generate(anyString(), anyString())).thenThrow(
                new ChatModelException(ChatModelException.Reason.TIMEOUT, "timeout"));

        assertThatThrownBy(() -> service.ask("session-1", new AskQuestionRequest("如何监测？", null)))
                .isInstanceOf(com.kbagent.common.error.BusinessException.class)
                .satisfies(error -> {
                    var business = (com.kbagent.common.error.BusinessException) error;
                    assertThat(business.status().value()).isEqualTo(504);
                    assertThat(business.code()).isEqualTo(50401);
                });
        verify(repository).failAssistant(anyString(), anyString(), anyString());
    }

    @Test
    void mapsChatRateLimitToRetryableServiceUnavailable() {
        RetrievedChunk chunk = new RetrievedChunk("chunk-1", "doc-1", "规范.pdf", 3, 7, "监测要求原文", 0.91);
        when(retrieval.retrieve("kb-1", "如何监测？")).thenReturn(List.of(chunk));
        when(model.model()).thenReturn("test-model");
        when(model.generate(anyString(), anyString())).thenThrow(
                new ChatModelException(ChatModelException.Reason.RATE_LIMIT, "rate limit"));

        assertThatThrownBy(() -> service.ask("session-1", new AskQuestionRequest("如何监测？", null)))
                .isInstanceOf(com.kbagent.common.error.BusinessException.class)
                .satisfies(error -> {
                    var business = (com.kbagent.common.error.BusinessException) error;
                    assertThat(business.status().value()).isEqualTo(503);
                    assertThat(business.code()).isEqualTo(50302);
                });
    }

    private void stubPersistedMessages(boolean refused, String answer, List<Citation> citations) {
        AtomicInteger reads = new AtomicInteger();
        when(repository.findMessage(anyString())).thenAnswer(invocation -> {
            String id = invocation.getArgument(0);
            ChatRole role = reads.getAndIncrement() % 2 == 0 ? ChatRole.USER : ChatRole.ASSISTANT;
            if (role == ChatRole.USER) {
                return java.util.Optional.of(new ChatMessage(id, "session-1", role, "问题", MessageStatus.COMPLETED,
                        false, null, Instant.now(), List.of(), null));
            }
            return java.util.Optional.of(new ChatMessage(id, "session-1", role, answer, MessageStatus.COMPLETED,
                    refused, refused ? null : "test-model", Instant.now(), citations, null));
        });
    }
}
