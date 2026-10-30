package com.runb.api.modules.auth.dto;

/** 아이디 찾기 결과. 이메일 인증을 마친 본인에게만 주므로 가리지 않고 그대로 보여준다. */
public record FindLoginIdResponse(
        String loginId
) {
}
