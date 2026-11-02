package com.runb.api.modules.crew.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.runb.api.global.dto.CoordinateRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.LocalDateTime;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 모임 인원의 최소값(1명)은 요청 DTO 의 Bean Validation 에서, 최대값(4명)은 Service 에서 검사한다
class CrewCreateRequestTest {

    private static final CoordinateRequest POINT = new CoordinateRequest(37.5260, 126.9340);

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    private Set<ConstraintViolation<CrewCreateRequest>> validateMaxParticipants(Integer maxParticipants) {
        return validator.validate(new CrewCreateRequest(12L, "여의도 한강공원 코스", LocalDateTime.of(2099, 10, 25, 7, 30),
                null, maxParticipants, null, null, POINT, POINT));
    }

    @Test
    @DisplayName("모임 인원 1명(방장 혼자)은 검증을 통과한다")
    void oneParticipant() {
        assertThat(validateMaxParticipants(1)).isEmpty();
    }

    @Test
    @DisplayName("모임 인원을 비우면 검증을 통과한다 (서버 기본 4명)")
    void defaultParticipants() {
        assertThat(validateMaxParticipants(null)).isEmpty();
    }

    @Test
    @DisplayName("모임 인원이 0명이면 400")
    void zeroParticipants() {
        assertThat(validateMaxParticipants(0))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("모집 인원은 1명 이상으로 설정해야 합니다.");
    }

    private Set<ConstraintViolation<CrewCreateRequest>> validateConfirmMinutes(Integer confirmMinutes) {
        return validator.validate(new CrewCreateRequest(12L, "여의도 한강공원 코스", LocalDateTime.of(2099, 10, 25, 7, 30),
                null, null, null, confirmMinutes, POINT, POINT));
    }

    @Test
    @DisplayName("참가확정시간 30분은 검증을 통과한다")
    void maxConfirmMinutes() {
        assertThat(validateConfirmMinutes(30)).isEmpty();
    }

    @Test
    @DisplayName("참가확정시간이 30분을 넘으면 400")
    void overMaxConfirmMinutes() {
        assertThat(validateConfirmMinutes(35))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("참가확정시간은 최대 30분입니다.");
    }
}
