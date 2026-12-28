package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.util.XlsxUtils;
import com.xingong.activitymanage.system.controller.MajorController;
import com.xingong.activitymanage.system.dto.MajorDTO;
import com.xingong.activitymanage.system.dto.MajorQuery;
import com.xingong.activitymanage.system.dto.OrganizationDTO;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.xingong.activitymanage.system.entity.*;
import com.xingong.activitymanage.system.mapper.*;
import com.xingong.activitymanage.system.service.StudentService;
import com.xingong.activitymanage.system.vo.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MajorOrganizationTest {
    private final MajorMapper majors = mock(MajorMapper.class);
    private final OrganizationMapper orgs = mock(OrganizationMapper.class);
    private final MajorServiceImpl service = new MajorServiceImpl(majors, orgs);

    private Organization org(long id, String type, Long parent, int status) {
        Organization o = new Organization();
        o.setId(id);
        o.setOrgType(type);
        o.setParentId(parent);
        o.setStatus(status);
        when(orgs.lockForMajor(id)).thenReturn(o);
        return o;
    }

    private MajorDTO dto(Long id) {
        MajorDTO dto = new MajorDTO();
        dto.setOrganizationId(id);
        dto.setMajorName("测试专业");
        dto.setMajorCode("CS");
        return dto;
    }

    @Test
    void allowSameMajorInCollegeAndDepartment() {
        org(2, "COLLEGE", 1L, 1);
        org(3, "DEPARTMENT", 2L, 1);
        service.add(dto(2L));
        service.add(dto(3L));
        verify(majors).insert(argThat(m -> m.getOrganizationId().equals(2L)));
        verify(majors).insert(argThat(m -> m.getOrganizationId().equals(3L)));
        when(majors.insert(any())).thenThrow(new DuplicateKeyException("duplicate"));
        assertThrows(BusinessException.class, () -> service.add(dto(2L)));
    }

    @Test
    void rejectInvalidOrganizations() {
        org(1, "SCHOOL", null, 1);
        org(2, "FUNCTIONAL_DEPARTMENT", 1L, 1);
        org(3, "COLLEGE", 1L, 0);
        org(4, "DEPARTMENT", 3L, 1);
        org(5, "DEPARTMENT", 1L, 1);
        org(6, "DEPARTMENT", 7L, 1);
        for (Long id : new Long[]{null, 1L, 2L, 3L, 4L, 5L, 6L, 7L})
            assertThrows(BusinessException.class, () -> service.add(dto(id)));
        verifyNoInteractions(majors);
    }

    @Test
    void onlyExistingUnassignedCanStayUnassigned() {
        Major historical = new Major();
        historical.setId(9L);
        when(majors.lockById(9L)).thenReturn(historical);
        service.update(9L, dto(null));
        assertNull(historical.getOrganizationId());
        org(2, "COLLEGE", 1L, 1);
        service.update(9L, dto(2L));
        assertEquals(2L, historical.getOrganizationId());
        assertThrows(BusinessException.class, () -> service.update(9L, dto(null)));
    }

    @Test
    void bindFiltersAndKeepLegacyListRequest() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new MajorController(service)).build();
        mvc.perform(get("/api/system/major/list")).andExpect(status().isOk());
        verify(majors).search(new MajorQuery(null, null, null, null, null));
        mvc.perform(get("/api/system/major/list").param("unassigned", "true")
                .param("majorName", "专业").param("majorCode", "CS")).andExpect(status().isOk());
        verify(majors).search(new MajorQuery(null, null, "CS", "专业", true));
        mvc.perform(get("/api/system/major/list").param("collegeId", "2")
                .param("departmentId", "3")).andExpect(status().isOk());
        verify(majors).search(new MajorQuery(2L, 3L, null, null, null));
    }

    @Test
    void preventConvertingAssignedCollegeToFunctionalDepartment() {
        Organization school = org(1, "SCHOOL", null, 1);
        Organization college = org(2, "COLLEGE", 1L, 1);
        school.setOrgCode("S");
        college.setOrgCode("C");
        when(orgs.lockTree()).thenReturn(List.of(school, college));
        when(orgs.hasMajors(2L)).thenReturn(true);
        var change = new OrganizationDTO(1L, "C", "测试", "FUNCTIONAL_DEPARTMENT", 0, 1, null);
        assertThrows(BusinessException.class, () -> new OrganizationServiceImpl(orgs).update(2L, change));
        verify(orgs, never()).update(any());
    }

    private MajorVO major(long id, String name, String code, String org) {
        MajorVO m = new MajorVO();
        m.setId(id);
        m.setMajorName(name);
        m.setMajorCode(code);
        m.setOrganizationCode(org);
        return m;
    }

    @Test
    void importAndConfirmOnlyTheChosenClass() {
        LoginUser admin = new LoginUser();
        admin.setUserId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(admin, null));
        try {
            checkImport();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void checkImport() {
        StudentImportMapper batches = mock(StudentImportMapper.class);
        StudentService students = mock(StudentService.class);
        GradeMapper grades = mock(GradeMapper.class);
        StudentClassMapper classes = mock(StudentClassMapper.class);
        StudentImportServiceImpl imports = new StudentImportServiceImpl(batches, mock(StudentCredentialCipher.class),
                students, mock(StudentMapper.class), mock(SysUserMapper.class), majors, grades, classes);
        when(majors.selectMajorList()).thenReturn(List.of(major(1,"同名","CS","A"),
                major(2,"同名","CS","B"), major(3,"历史","SE",null)));
        GradeVO grade = new GradeVO();
        grade.setId(20L);
        grade.setMajorId(2L);
        grade.setGradeName("2025");
        GradeVO old = new GradeVO();
        old.setId(30L);
        old.setMajorId(3L);
        old.setGradeName("2025");
        when(grades.selectGradeList(null)).thenReturn(List.of(grade, old));
        ClassVO selected = new ClassVO();
        selected.setId(200L);
        selected.setGradeId(20L);
        selected.setMajorName("同名");
        selected.setGradeName("2025");
        selected.setClassName("一班");
        ClassVO legacy = new ClassVO();
        legacy.setId(300L);
        legacy.setGradeId(30L);
        legacy.setMajorName("历史");
        legacy.setGradeName("2025");
        legacy.setClassName("一班");
        when(classes.selectClassList(null)).thenReturn(List.of(selected, legacy));

        String[] headers = {"学号","姓名","专业","年级","班级","专业编码","组织编码"};
        byte[] file = XlsxUtils.writeSheet("测试", headers, List.of(
                new Object[]{"1","甲","同名","2025","一班","","B"},
                new Object[]{"2","乙","同名","2025","一班","",""},
                new Object[]{"3","丙","","2025","一班","CS",""},
                new Object[]{"4","丁","","2025","一班","SE",""},
                new Object[]{"5","戊","同名","2025","一班","SE","B"},
                new Object[]{"6","己","同名","2025","一班","CS","A"}));
        StudentImportPreviewVO preview = imports.preview(new MockMultipartFile("file","test.xlsx",null,file));
        assertEquals(2, preview.getImportable());
        assertEquals(4, preview.getInvalid());
        assertTrue(preview.getRows().get(1).getMessage().contains("多个专业"));
        assertTrue(preview.getRows().get(2).getMessage().contains("多个专业"));
        assertEquals("历史", preview.getRows().get(3).getMajorName());
        ArgumentCaptor<StudentImportBatch> batch = ArgumentCaptor.forClass(StudentImportBatch.class);
        verify(batches).insertBatch(batch.capture());
        @SuppressWarnings({"unchecked", "rawtypes"})
        ArgumentCaptor<List<StudentImportRow>> captured = ArgumentCaptor.forClass((Class) List.class);
        verify(batches).insertRows(captured.capture());
        List<StudentImportRow> rows = captured.getValue();
        when(batches.selectBatchByNo(preview.getSessionId())).thenReturn(batch.getValue());
        when(batches.selectRowsByBatchId(null)).thenReturn(rows);
        when(batches.markProcessing(anyString(), any())).thenReturn(1);
        imports.confirm(preview.getSessionId());
        verify(students).createImported(argThat(s -> s.getClassId().equals(200L) && s.getStudentNo().equals("1")));
        verify(students).createImported(argThat(s -> s.getClassId().equals(300L) && s.getStudentNo().equals("4")));

        byte[] oldFile = XlsxUtils.writeSheet("旧模板", new String[]{"学号","姓名","手机号","专业","年级","班级"},
                List.<Object[]>of(new Object[]{"7","庚","","历史","2025","一班"}));
        assertEquals(1, imports.preview(new MockMultipartFile("file","old.xlsx",null,oldFile)).getImportable());
    }
}
