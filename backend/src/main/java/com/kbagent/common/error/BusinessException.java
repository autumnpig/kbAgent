package com.kbagent.common.error;

import org.springframework.http.HttpStatus;

public class BusinessException extends RuntimeException {

    private final int code;
    private final HttpStatus status;

    public BusinessException(HttpStatus status, int code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int code() {
        return code;
    }

    public HttpStatus status() {
        return status;
    }
}
