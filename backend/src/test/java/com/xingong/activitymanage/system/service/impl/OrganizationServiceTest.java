package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.framework.security.RoleCheckAspect;
import com.xingong.activitymanage.system.controller.OrganizationController;
import com.xingong.activitymanage.system.dto.OrganizationDTO;
import com.xingong.activitymanage.system.entity.Organization;
import com.xingong.activitymanage.system.mapper.OrganizationMapper;
import com.xingong.activitymanage.system.vo.OrganizationVO;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrganizationServiceTest {
    private final OrganizationMapper mapper = mock(OrganizationMapper.class);
    private final OrganizationServiceImpl service = new OrganizationServiceImpl(mapper);

    private OrganizationVO node(long id, Long parent, String type) {
        OrganizationVO n = new OrganizationVO();
        n.setId(id);
        n.setOrgType(type);
        n.setOrgCode("N" + id);
        n.setParentId(parent);
        n.setStatus(1);
        return n;
    }

    private final OrganizationVO school = node(1, null, "SCHOOL");
    private final OrganizationVO college = node(2, 1L, "COLLEGE");
    private final OrganizationVO dept = node(3, 2L, "DEPARTMENT");

    private OrganizationDTO dto(Long parent, String type) {
        return new OrganizationDTO(parent, "NEW", "测试", type, 0, 1, null);
    }

    @Test
    void createAllLevels() {
        doAnswer(call -> {
            Organization n = call.getArgument(0);
            n.setId(9L);
            return null;
        }).when(mapper).insert(any());
        assertEquals(9L, service.add(dto(null, "SCHOOL")));
        when(mapper.lockTree()).thenReturn(List.of(school));
        assertEquals(9L, service.add(dto(1L, "COLLEGE")));
        assertEquals(9L, service.add(dto(1L, "FUNCTIONAL_DEPARTMENT")));
        when(mapper.lockTree()).thenReturn(List.of(school, college));
        assertEquals(9L, service.add(dto(2L, "DEPARTMENT")));
        verify(mapper, times(4)).insert(any());
    }

    @Test
    void rejectDuplicateAndWrongParents() {
        when(mapper.lockTree()).thenReturn(List.of(school, college));
        for (OrganizationDTO d : List.of(dto(null, "SCHOOL"), dto(1L, "DEPARTMENT"),
                dto(null, "COLLEGE"), dto(2L, "FUNCTIONAL_DEPARTMENT"), dto(99L, "COLLEGE"),
                new OrganizationDTO(1L, "n2", "重复编码", "COLLEGE", 0, 1, null))) {
            assertThrows(BusinessException.class, () -> service.add(d));
        }
        verify(mapper, never()).insert(any());
    }

    @Test
    void preventCyclesAndIncompatibleTypeChanges() {
        when(mapper.lockTree()).thenReturn(List.of(school, college, dept));
        assertThrows(BusinessException.class, () -> service.update(2L, dto(3L, "COLLEGE")));
        assertThrows(BusinessException.class, () -> service.update(2L, dto(2L, "COLLEGE")));
        assertThrows(BusinessException.class, () -> service.update(2L, dto(1L, "FUNCTIONAL_DEPARTMENT")));
        verify(mapper, never()).update(any());
    }

    @Test
    void protectChildrenAndBusinessReferences() {
        when(mapper.lockTree()).thenReturn(List.of(school, college));
        assertThrows(BusinessException.class, () -> service.delete(1L));
        verify(mapper, never()).delete(1L);
        doThrow(new DataIntegrityViolationException("FK")).when(mapper).delete(2L);
        assertThrows(BusinessException.class, () -> service.delete(2L));
    }

    @Test
    void assembleTreeRegardlessOfParentOrder() {
        when(mapper.list()).thenReturn(List.of(dept, college, school));
        assertEquals(List.of(school), service.tree());
        assertEquals(List.of(college), school.getChildren());
        assertEquals(List.of(dept), college.getChildren());
    }

    @Test
    void disableBottomUpAndEnableTopDown() {
        when(mapper.lockTree()).thenReturn(List.of(school, college));
        assertThrows(BusinessException.class, () -> service.changeStatus(1L, 0));
        school.setStatus(1);
        service.changeStatus(2L, 0);
        service.changeStatus(1L, 0);
        assertThrows(BusinessException.class, () -> service.add(dto(1L, "COLLEGE")));
        assertThrows(BusinessException.class, () -> service.changeStatus(2L, 1));
        college.setStatus(0);
        service.changeStatus(1L, 1);
        service.changeStatus(2L, 1);
        verify(mapper, times(4)).update(any());
    }

    @Test
    void nonAdminCannotCallAnyEndpoint() {
        AspectJProxyFactory factory = new AspectJProxyFactory(new OrganizationController(service));
        factory.addAspect(new RoleCheckAspect());
        OrganizationController api = factory.getProxy();
        LoginUser user = new LoginUser();
        user.setRoles(List.of("STUDENT", "ACTIVITY_OWNER"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
        try {
            assertThrows(BusinessException.class, api::tree);
            assertThrows(BusinessException.class, () -> api.detail(1L));
            assertThrows(BusinessException.class, () -> api.add(dto(null, "SCHOOL")));
            assertThrows(BusinessException.class, () -> api.update(1L, dto(null, "SCHOOL")));
            assertThrows(BusinessException.class, () -> api.status(1L, new OrganizationController.StatusRequest(0)));
            assertThrows(BusinessException.class, () -> api.delete(1L));
            verifyNoInteractions(mapper);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
