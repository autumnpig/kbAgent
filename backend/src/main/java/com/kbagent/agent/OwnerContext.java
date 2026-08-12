package com.kbagent.agent;

import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

@Component
public class OwnerContext {
    private final String cookieName; private final byte[] secret; private final boolean secure; private final Duration maxAge;
    public OwnerContext(@Value("${kbagent.agent.owner-cookie-name:kbagent_owner}")String cookieName,
                        @Value("${kbagent.agent.owner-cookie-secret}")String secret,
                        @Value("${kbagent.agent.owner-cookie-secure:false}")boolean secure,
                        @Value("${kbagent.agent.owner-cookie-max-age:30d}")Duration maxAge){
        if(secret==null||secret.length()<16)throw new IllegalStateException("AGENT_OWNER_COOKIE_SECRET 至少 16 个字符");
        this.cookieName=cookieName;this.secret=secret.getBytes(StandardCharsets.UTF_8);this.secure=secure;this.maxAge=maxAge;
    }
    public String resolve(HttpServletRequest request,HttpServletResponse response){
        if(request.getCookies()!=null)for(Cookie cookie:request.getCookies())if(cookieName.equals(cookie.getName())){String owner=verify(cookie.getValue());if(owner!=null)return owner;}
        String owner=UUID.randomUUID().toString();String value=owner+"."+sign(owner);
        response.addHeader("Set-Cookie",ResponseCookie.from(cookieName,value).httpOnly(true).secure(secure).sameSite("Lax").path("/").maxAge(maxAge).build().toString());return owner;
    }
    String issue(String owner){return owner+"."+sign(owner);}
    private String verify(String value){int dot=value.lastIndexOf('.');if(dot<=0)return null;String owner=value.substring(0,dot);if(owner.length()>100)return null;
        return java.security.MessageDigest.isEqual(sign(owner).getBytes(StandardCharsets.US_ASCII),value.substring(dot+1).getBytes(StandardCharsets.US_ASCII))?owner:null;}
    private String sign(String owner){try{Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret,"HmacSHA256"));return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(owner.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException("无法签名 owner cookie",e);}}
}
