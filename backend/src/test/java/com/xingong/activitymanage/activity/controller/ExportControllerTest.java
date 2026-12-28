package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.service.AttendanceService;
import com.xingong.activitymanage.activity.service.DashboardService;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.vo.AttendanceVO;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import com.xingong.activitymanage.activity.vo.dashboard.DashboardStatsVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 导出接口的纯单元测试：只校验响应头、表头与真实字段映射，不连接数据库。
 * 端到端数据正确性由对应的 service 查询保证。
 */
class ExportControllerTest {

    @Test
    void registrationExportUsesRealFieldsAndUnifiedTimeFormat() throws Exception {
        RegistrationService service = mock(RegistrationService.class);
        RegistrationVO row = new RegistrationVO();
        row.setId(11L);
        row.setActivityId(2L);
        row.setActivityName("校园志愿活动");
        row.setStudentName("张三");
        row.setStudentNo("2026001");
        row.setMajorName("软件工程");
        row.setGradeName("2026级");
        row.setClassName("软工1班");
        row.setStatus(2);
        row.setRegisterTime(LocalDateTime.of(2026, 11, 1, 10, 0, 5));
        row.setCancelReason(null);
        row.setCheckTime(LocalDateTime.of(2026, 11, 1, 10, 30, 0));
        when(service.listForExport(any(RegistrationQuery.class))).thenReturn(List.of(row));

        ResponseEntity<byte[]> response = new RegistrationController(service).export(2L, new RegistrationQuery());

        assertXlsx(response);
        String sheet = sheetXml(response);
        assertTrue(sheet.contains("报名记录ID"), "缺表头");
        assertTrue(sheet.contains("报名状态"), "缺表头");
        assertTrue(sheet.contains("校园志愿活动"), "缺活动名称");
        assertTrue(sheet.contains("2026001"), "缺学号");
        assertTrue(sheet.contains("待确认"), "报名状态 2 必须显示为待确认");
        assertTrue(sheet.contains("2026-11-01 10:00:05"), "时间格式不统一");
        assertTrue(sheet.contains("已签到"), "缺签到状态");
        assertTrue(sheet.contains("2026-11-01 10:30:00"), "缺签到时间");
    }

    @Test
    void registrationExportRejectsEmptyData() {
        RegistrationService service = mock(RegistrationService.class);
        when(service.listForExport(any(RegistrationQuery.class))).thenReturn(List.of());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> new RegistrationController(service).export(2L, new RegistrationQuery()));
        assertEquals("该活动暂无报名记录", ex.getMessage());
    }

    @Test
    void attendanceExportUsesRealCheckInData() throws Exception {
        AttendanceService service = mock(AttendanceService.class);
        AttendanceVO row = new AttendanceVO();
        row.setId(21L);
        row.setRegistrationId(11L);
        row.setActivityId(2L);
        row.setActivityName("校园志愿活动");
        row.setStudentName("张三");
        row.setStudentNo("2026001");
        row.setClassName("软工1班");
        row.setCheckTime(LocalDateTime.of(2026, 11, 2, 9, 30, 0));
        when(service.listForExport(2L)).thenReturn(List.of(row));

        ResponseEntity<byte[]> response = new AttendanceController(service).export(2L);

        assertXlsx(response);
        String sheet = sheetXml(response);
        assertTrue(sheet.contains("签到时间"), "缺签到时间表头");
        assertTrue(sheet.contains("校园志愿活动"), "缺活动名称");
        assertTrue(sheet.contains("2026-11-02 09:30:00"), "签到时间未按统一格式输出");
    }

    @Test
    void attendanceExportRejectsEmptyData() {
        AttendanceService service = mock(AttendanceService.class);
        when(service.listForExport(2L)).thenReturn(List.of());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> new AttendanceController(service).export(2L));
        assertEquals("该活动暂无签到记录", ex.getMessage());
    }

    @Test
    void dashboardExportContainsOnlyExistingStatistics() throws Exception {
        DashboardService service = mock(DashboardService.class);
        DashboardStatsVO stats = new DashboardStatsVO();
        stats.setScope("MINE");
        stats.setTotalActivities(3L);
        stats.setCurrentRegistrations(8L);
        stats.setHistoricalRegistrations(10L);
        stats.setCheckedIn(6L);
        stats.setLimitedCapacity(20L);
        stats.setRegistrationRate(40.0);
        stats.setAttendanceRate(75.0);
        stats.setGeneratedAt(LocalDateTime.of(2026, 11, 10, 9, 0, 0));
        when(service.stats(any())).thenReturn(stats);

        ResponseEntity<byte[]> response = new DashboardController(service).export(null);

        assertXlsx(response);
        String sheet = sheetXml(response);
        assertTrue(sheet.contains("活动总数"));
        assertTrue(sheet.contains("仅本人创建的活动"), "统计范围说明缺失");
        assertTrue(sheet.contains("40.0%"), "报名率未按百分比输出");
        assertTrue(sheet.contains("2026-11-10 09:00:00"), "统计时间格式不统一");
    }

    @Test
    void dashboardExportRejectsEmptyScope() {
        DashboardService service = mock(DashboardService.class);
        DashboardStatsVO stats = new DashboardStatsVO();
        stats.setTotalActivities(0L);
        when(service.stats(any())).thenReturn(stats);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> new DashboardController(service).export(null));
        assertEquals("当前统计范围内没有可导出的数据", ex.getMessage());
    }

    private static void assertXlsx(ResponseEntity<byte[]> response) {
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertNotNull(response.getHeaders().getContentType());
        assertTrue(response.getHeaders().getContentType().toString().contains("spreadsheetml"));
        String disposition = response.getHeaders().getFirst("Content-Disposition");
        assertNotNull(disposition);
        assertTrue(disposition.contains("filename*=UTF-8''"), "缺少中文文件名编码");
    }

    private static String sheetXml(ResponseEntity<byte[]> response) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(response.getBody()))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if ("xl/worksheets/sheet1.xml".equals(entry.getName())) {
                    return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError("xlsx 中缺少 sheet1.xml");
    }
}
