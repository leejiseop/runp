package com.runb.api.modules.crew.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 댓글 내용 검증은 요청 DTO 의 Bean Validation 에서만 한다. 위반 시 컨트롤러 @Valid 에서 400 으로 응답된다.
class CrewCommentRequestTest {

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

    @Test
    @DisplayName("100자 이하 댓글은 검증을 통과한다")
    void validContent() {
        Set<ConstraintViolation<CrewCommentRequest>> violations =
                validator.validate(new CrewCommentRequest("a".repeat(100)));

        assertThat(violations).isEmpty();
    }

    @Test
    @DisplayName("100자를 넘는 댓글은 400")
    void tooLongContent() {
        Set<ConstraintViolation<CrewCommentRequest>> violations =
                validator.validate(new CrewCommentRequest("a".repeat(101)));

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("댓글은 100자 이하로 입력해 주세요.");
    }

    @Test
    @DisplayName("빈 내용(공백만 포함)인 댓글은 400")
    void blankContent() {
        Set<ConstraintViolation<CrewCommentRequest>> violations =
                validator.validate(new CrewCommentRequest("   "));

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("댓글 내용을 입력해 주세요.");
    }
}
