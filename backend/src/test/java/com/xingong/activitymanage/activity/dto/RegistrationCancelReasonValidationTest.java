package com.xingong.activitymanage.activity.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 代取消报名原因长度校验（不访问数据库）。
 *
 * <p>DTO 与 Service 均允许 1~500 字；超过 500 字必须由 @Valid 在进入 Service 前拒绝。</p>
 */
class RegistrationCancelReasonValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private RegistrationCancelDTO dto(String reason) {
        RegistrationCancelDTO dto = new RegistrationCancelDTO();
        dto.setReason(reason);
        return dto;
    }

    @Test
    void 取消原因1字通过校验() {
        assertTrue(validator.validate(dto("原")).isEmpty());
    }

    @Test
    void 取消原因200字通过校验() {
        assertTrue(validator.validate(dto("原".repeat(200))).isEmpty());
    }

    @Test
    void 取消原因201字通过校验() {
        assertTrue(validator.validate(dto("原".repeat(201))).isEmpty());
    }

    @Test
    void 取消原因500字通过校验() {
        assertTrue(validator.validate(dto("原".repeat(500))).isEmpty());
    }

    @Test
    void 取消原因501字被拒绝() {
        assertFalse(validator.validate(dto("原".repeat(501))).isEmpty());
    }

    @Test
    void 空字符串和纯空白被拒绝() {
        assertFalse(validator.validate(dto("")).isEmpty());
        assertFalse(validator.validate(dto("   ")).isEmpty());
        assertFalse(validator.validate(dto(null)).isEmpty());
    }
}
