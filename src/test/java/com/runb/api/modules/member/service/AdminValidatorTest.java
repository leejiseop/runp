package com.runb.api.modules.member.service;

import com.runb.api.exception.ForbiddenException;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminValidatorTest {

    private final AdminValidator adminValidator = new AdminValidator(Set.of(1L, 2L));

    @Test
    void 설정에_적은_회원_id_는_통과한다() {
        assertThatCode(() -> adminValidator.validateAdmin(1L)).doesNotThrowAnyException();
        assertThatCode(() -> adminValidator.validateAdmin(2L)).doesNotThrowAnyException();
    }

    @Test
    void 설정에_없는_회원_id_는_403() {
        assertThatThrownBy(() -> adminValidator.validateAdmin(3L)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> adminValidator.validateAdmin(null)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void 설정이_비어_있으면_아무도_통과하지_못한다() {
        AdminValidator empty = new AdminValidator(Set.of());

        assertThatThrownBy(() -> empty.validateAdmin(1L)).isInstanceOf(ForbiddenException.class);
    }
}
