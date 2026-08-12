package com.kbagent.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AgentInputValidatorTest {
    private final ObjectMapper mapper=new ObjectMapper();private final AgentInputValidator validator=new AgentInputValidator();
    @Test void acceptsValidInput()throws Exception{assertDoesNotThrow(()->validator.validate(mapper.readTree("""
            {"platformName":"演示平台","inspectionDate":"2026-08-12","inspector":"测试员","summary":"运行正常","issues":[]}
            """)));}
    @Test void rejectsUnknownAndInvalidSeverity()throws Exception{
        assertThrows(IllegalArgumentException.class,()->validator.validate(mapper.readTree("""
                {"platformName":"演示平台","inspectionDate":"2026-08-12","inspector":"测试员","summary":"异常","issues":[{"title":"问题","severity":"URGENT","description":"描述","recommendation":"建议"}],"secret":"x"}
                """)));
    }
}
