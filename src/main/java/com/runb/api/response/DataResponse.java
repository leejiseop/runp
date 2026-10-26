package com.runb.api.response;

import lombok.Getter;

@Getter
public class DataResponse<T> extends ResponseDTO {
    private T data;

    private DataResponse(T data) {
        super(StatusCode.OK.getStatus(), StatusCode.OK.getMessage());
        this.data = data;
    }

    // 상태 코드를 골라서 봉투를 만드는 생성자
    // 예: StatusCode.CREATED를 넘기면 code=201, message="Created"
    private DataResponse(StatusCode statusCode, T data) {
        super(statusCode.getStatus(), statusCode.getMessage()); // 넘겨받은 코드로 부모 칸 채우기
        this.data = data;
    }

    public static <T> DataResponse<T> of(T data) {
        return new DataResponse<>(data);
    }

    // 사용 예: DataResponse.of(StatusCode.CREATED, response) -> 201 Created
    // 이름이 같은 of라도 넘기는 값의 개수/종류가 다르면 알아서 구분(오버로딩)
    public static <T> DataResponse<T> of(StatusCode statusCode, T data) {
        return new DataResponse<>(statusCode, data);
    }
}
