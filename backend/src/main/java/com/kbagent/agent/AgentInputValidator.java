package com.kbagent.agent;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Iterator;
import java.util.Set;

@Component
public class AgentInputValidator {
    private static final Set<String> ROOT = Set.of("platformName", "inspectionDate", "inspector", "summary", "issues");
    private static final Set<String> ISSUE = Set.of("title", "severity", "description", "recommendation");
    private static final Set<String> SEVERITY = Set.of("LOW", "MEDIUM", "HIGH");

    public void validate(JsonNode input) {
        if (input == null || !input.isObject()) fail("input 必须是对象");
        rejectUnknown(input, ROOT, "input");
        text(input, "platformName", 120);
        text(input, "inspector", 100);
        text(input, "summary", 4000);
        try { LocalDate.parse(text(input, "inspectionDate", 10)); }
        catch (DateTimeParseException exception) { fail("inspectionDate 必须是 YYYY-MM-DD"); }
        JsonNode issues = input.get("issues");
        if (issues == null || !issues.isArray() || issues.size() > 100) fail("issues 必须是最多 100 项的数组");
        for (int index = 0; index < issues.size(); index++) {
            JsonNode issue = issues.get(index);
            if (!issue.isObject()) fail("issues[" + index + "] 必须是对象");
            rejectUnknown(issue, ISSUE, "issues[" + index + "]");
            text(issue, "title", 200); text(issue, "description", 2000); text(issue, "recommendation", 2000);
            if (!SEVERITY.contains(text(issue, "severity", 6))) fail("severity 必须是 LOW、MEDIUM 或 HIGH");
        }
    }

    private String text(JsonNode node, String field, int max) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank() || value.asText().length() > max)
            fail(field + " 必须是 1 到 " + max + " 个字符的字符串");
        return value.asText().strip();
    }
    private void rejectUnknown(JsonNode node, Set<String> allowed, String path) {
        Iterator<String> fields = node.fieldNames();
        while (fields.hasNext()) { String field = fields.next(); if (!allowed.contains(field)) fail(path + " 包含未知字段: " + field); }
    }
    private void fail(String message) { throw new IllegalArgumentException(message); }
}
