package com.kbagent.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EvidencePolicyTest {

    private final EvidencePolicy policy = new EvidencePolicy();
    private final List<RetrievedChunk> evidence = List.of(new RetrievedChunk(
            "chunk", "document", "资料.docx", null, 0,
            "A 区人员沿东侧林道疏散，路线长 1.4 千米。网络中断时先完成电话报告。", 0.1));

    @Test
    void acceptsQuestionWhoseInformativeTermsAreCovered() {
        assertThat(policy.isSupported("A 区疏散路线多长？", evidence)).isTrue();
    }

    @Test
    void rejectsQuestionAboutUnsupportedRealWorldDetails() {
        assertThat(policy.isSupported("最近的真实医院地址和急诊电话是多少？", evidence)).isFalse();
        assertThat(policy.isSupported("各村的真实常住人口和家庭数量是多少？", evidence)).isFalse();
        assertThat(policy.isSupported("化学品泄漏应使用哪一种中和剂以及多少剂量？", evidence)).isFalse();
    }
}
