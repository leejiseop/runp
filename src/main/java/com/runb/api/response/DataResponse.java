package com.runb.api.response;

import lombok.Getter;

@Getter
public class DataResponse<T> extends ResponseDTO {
    private T data;

    private DataResponse(StatusCode statusCode, T data) {
        super(statusCode.getStatus(), statusCode.getMessage());
        this.data = data;
    }

    public static <T> DataResponse<T> of(T data) {
        return new DataResponse<>(StatusCode.OK, data);
    }

    // 201 Created 처럼 OK 가 아닌 성공 코드를 함께 내려줄 때 사용한다.
    public static <T> DataResponse<T> of(StatusCode statusCode, T data) {
        return new DataResponse<>(statusCode, data);
    }
}
