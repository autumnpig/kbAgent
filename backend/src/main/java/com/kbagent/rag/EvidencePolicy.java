package com.kbagent.rag;

import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class EvidencePolicy {

    private static final List<String> QUESTION_PHRASES = List.of(
            "青岚谷演示区", "青岚谷", "星河镇", "是什么关系", "请给出", "手册中的",
            "是什么", "有哪些", "分别", "如何", "怎样", "多少", "为什么", "是否",
            "需要", "应怎么", "有什么", "哪一种", "哪些", "最近", "真实"
    );
    private static final Set<Integer> GENERIC = "的了和或是在为时吗个各能会应将把到与及".codePoints()
            .collect(HashSet::new, Set::add, Set::addAll);
    private static final Pattern OUT_OF_CORPUS_DETAILS = Pattern.compile(
            "(真实|最近).*(地址|电话|医院)|(人口|家庭数量|常住人口)|(化学品|中和剂|剂量)");

    public boolean isSupported(String question, List<RetrievedChunk> chunks) {
        if (OUT_OF_CORPUS_DETAILS.matcher(question).find()) return false;
        Set<Integer> terms = informativeCodePoints(question);
        if (terms.size() < 2 || chunks.isEmpty()) return false;
        Set<Integer> evidence = new HashSet<>();
        for (RetrievedChunk chunk : chunks) chunk.content().codePoints().forEach(evidence::add);
        long supported = terms.stream().filter(evidence::contains).count();
        return supported >= 2 && supported / (double) terms.size() >= 0.55;
    }

    private Set<Integer> informativeCodePoints(String value) {
        String normalized = value;
        for (String phrase : QUESTION_PHRASES) normalized = normalized.replace(phrase, "");
        Set<Integer> result = new HashSet<>();
        normalized.codePoints()
                .filter(codePoint -> Character.isLetterOrDigit(codePoint))
                .filter(codePoint -> !GENERIC.contains(codePoint))
                .forEach(result::add);
        return result;
    }
}
