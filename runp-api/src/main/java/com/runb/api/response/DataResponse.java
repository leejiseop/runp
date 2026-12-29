package com.runb.api.response;

import lombok.Getter;

@Getter
public class DataResponse<T> extends ResponseDTO {
    private T data;

    // 상태 코드를 골라서 봉투를 만드는 생성자
    // 예: StatusCode.CREATED를 넘기면 code=201, message="Created"
    private DataResponse(StatusCode statusCode, T data) {
        this(statusCode, statusCode.getMessage(), data);
    }

    private DataResponse(StatusCode statusCode, String message, T data) {
        super(statusCode.getStatus(), message); // 넘겨받은 코드와 메시지로 부모 칸 채우기
        this.data = data;
    }

    // 기본 메시지 대신 안내 문구를 함께 내려줄 때 사용한다.
    // 사용 예: DataResponse.of(StatusCode.CONFLICT, "2주 안에 이미 평가한 상대입니다.", data) -> 409
    public static <T> DataResponse<T> of(StatusCode statusCode, String message, T data) {
        return new DataResponse<>(statusCode, message, data);
    }

    public static <T> DataResponse<T> of(T data) {
        return new DataResponse<>(StatusCode.OK, data);
    }

    // 201 Created 처럼 OK 가 아닌 성공 코드를 함께 내려줄 때 사용한다.
    // 사용 예: DataResponse.of(StatusCode.CREATED, response) -> 201 Created
    // 이름이 같은 of라도 넘기는 값의 개수/종류가 다르면 알아서 구분(오버로딩)
    public static <T> DataResponse<T> of(StatusCode statusCode, T data) {
        return new DataResponse<>(statusCode, data);
    }
}
