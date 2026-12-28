package com.xingong.activitymanage.common.exception;

import com.xingong.activitymanage.common.result.Result;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 全局参数类型异常处理：非数字 year/pageNum 等不应落入 500。
 */
class GlobalExceptionHandlerTest {

    @Test
    void 参数类型不匹配返回400并指出参数名() {
        MethodArgumentTypeMismatchException error = new MethodArgumentTypeMismatchException(
                "abc", Integer.class, "year", null, new NumberFormatException("For input string: abc"));
        Result<Void> result = new GlobalExceptionHandler("10MB").handleTypeMismatch(error);

        assertEquals(400, result.getCode());
        assertTrue(result.getMessage().contains("year"));
    }
}
