package com.runb.api.exception;

import lombok.Getter;

@Getter
public class ConflictException extends RuntimeException {

    // 409 응답의 data 로 함께 내려줄 값 (없으면 null)
    // 예: 매너 평가 2주 재평가 금지 → 다시 평가할 수 있는 시각
    private final Object data;

    public ConflictException(String message) {this(message, null);}

    public ConflictException(String message, Object data) {
        super(message);
        this.data = data;
    }
}
