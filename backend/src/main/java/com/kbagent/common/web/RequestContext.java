package com.kbagent.common.web;

import jakarta.servlet.http.HttpServletRequest;

public final class RequestContext {

    private RequestContext() {
    }

    public static String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.REQUEST_ID_ATTRIBUTE);
        return value == null ? "unknown" : value.toString();
    }
}
