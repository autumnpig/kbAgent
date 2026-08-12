package com.kbagent.agent;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import static org.junit.jupiter.api.Assertions.*;

class OwnerContextTest {
    private final OwnerContext context=new OwnerContext("kbagent_owner","0123456789abcdef-test-secret",false,java.time.Duration.ofDays(30));
    @Test void issuesHttpOnlySignedCookieAndRestoresOwner(){MockHttpServletRequest request=new MockHttpServletRequest();MockHttpServletResponse response=new MockHttpServletResponse();String owner=context.resolve(request,response);
        String header=response.getHeader("Set-Cookie");assertNotNull(header);assertTrue(header.contains("HttpOnly"));assertTrue(header.contains("SameSite=Lax"));
        String value=header.substring(header.indexOf('=')+1,header.indexOf(';'));MockHttpServletRequest repeat=new MockHttpServletRequest();repeat.setCookies(new Cookie("kbagent_owner",value));assertEquals(owner,context.resolve(repeat,new MockHttpServletResponse()));}
    @Test void tamperedCookieGetsNewOwner(){MockHttpServletRequest request=new MockHttpServletRequest();request.setCookies(new Cookie("kbagent_owner",context.issue("owner-a")+"x"));assertNotEquals("owner-a",context.resolve(request,new MockHttpServletResponse()));}
}
