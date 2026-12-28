package com.xingong.activitymanage.student.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.student.service.GrowthProfileService;
import com.xingong.activitymanage.student.vo.GrowthProfileVO;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 成长画像接口纯单元测试：只校验委托、返回结构与权限声明。
 * 真实统计口径由 {@code GrowthProfileTest} 覆盖。
 */
class GrowthProfileControllerTest {

    @Test
    void 接口委托服务并透传年份() {
        GrowthProfileService service = mock(GrowthProfileService.class);
        GrowthProfileVO vo = new GrowthProfileVO();
        vo.setYear(2026);
        when(service.getProfile(2026)).thenReturn(vo);

        Result<GrowthProfileVO> result = new GrowthProfileController(service).getProfile(2026);

        assertEquals(200, result.getCode());
        assertSame(vo, result.getData());
        verify(service).getProfile(2026);
    }

    @Test
    void 未传年份时由服务使用当前自然年() {
        GrowthProfileService service = mock(GrowthProfileService.class);
        GrowthProfileVO vo = new GrowthProfileVO();
        when(service.getProfile(null)).thenReturn(vo);

        Result<GrowthProfileVO> result = new GrowthProfileController(service).getProfile(null);

        assertSame(vo, result.getData());
        verify(service).getProfile(null);
    }

    @Test
    void 仅学生角色可访问且不接收学生ID参数() throws Exception {
        Method method = GrowthProfileController.class.getMethod("getProfile", Integer.class);
        RequiresRole annotation = method.getAnnotation(RequiresRole.class);

        assertEquals(1, annotation.value().length);
        assertEquals(Constants.ROLE_STUDENT, annotation.value()[0]);
        assertEquals(1, method.getParameterCount(), "接口只允许 year 参数，不能接收 studentId");
        assertEquals(Integer.class, method.getParameterTypes()[0]);
    }
}
