package com.runb.api.exception;

// 외부 API(ORS 등) 호출이 실패했을 때 502 로 내려준다
public class BadGatewayException extends RuntimeException {
    public BadGatewayException(String message) {
        super(message);
    }
}
