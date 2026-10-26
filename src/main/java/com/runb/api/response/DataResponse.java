package com.runb.api.response;

import lombok.Getter;

@Getter
public class DataResponse<T> extends ResponseDTO {
    private T data;

    private DataResponse(StatusCode statusCode, T data) {
        super(statusCode.getStatus(), statusCode.getMessage());
        this.data = data;
    }

    // 상태 코드를 골라서 봉투를 만드는 생성자
    // 예: StatusCode.CREATED를 넘기면 code=201, message="Created"
    private DataResponse(StatusCode statusCode, T data) {
        super(statusCode.getStatus(), statusCode.getMessage()); // 넘겨받은 코드로 부모 칸 채우기
        this.data = data;
    }

    public static <T> DataResponse<T> of(T data) {
        return new DataResponse<>(StatusCode.OK, data);
    }

    // 201 Created 처럼 OK 가 아닌 성공 코드를 함께 내려줄 때 사용한다.
    public static <T> DataResponse<T> of(StatusCode statusCode, T data) {
        return new DataResponse<>(statusCode, data);
    }

    // 사용 예: DataResponse.of(StatusCode.CREATED, response) -> 201 Created
    // 이름이 같은 of라도 넘기는 값의 개수/종류가 다르면 알아서 구분(오버로딩)
    public static <T> DataResponse<T> of(StatusCode statusCode, T data) {
        return new DataResponse<>(statusCode, data);
    }
}
