package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.dto.StudentActivityQuery;
import com.xingong.activitymanage.activity.service.EvaluationService;
import com.xingong.activitymanage.activity.service.StudentActivityService;
import com.xingong.activitymanage.activity.vo.EvaluationVO;
import com.xingong.activitymanage.activity.vo.StudentActivityVO;
import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.entity.ScheduleImport;
import com.xingong.activitymanage.schedule.mapper.ScheduleMapper;
import com.xingong.activitymanage.student.service.GrowthProfileService;
import com.xingong.activitymanage.student.service.StudentTagService;
import com.xingong.activitymanage.student.vo.StudentTagVO;
import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.service.StudentArchiveService;
import com.xingong.activitymanage.system.vo.StudentAccountVO;
import com.xingong.activitymanage.system.vo.StudentArchiveVO;
import com.xingong.activitymanage.system.vo.StudentBasicVO;
import com.xingong.activitymanage.system.vo.StudentScheduleVO;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 学生综合档案实现：只读聚合现有学生/账号/标签/课表/活动/评价/成长画像数据。
 *
 * <p>不新增统计口径：成长画像直接复用 {@link GrowthProfileService}，
 * 活动与评价直接复用学生端同一套 Mapper SQL，仅将学生身份从 JWT 改为受权限保护的路径参数。</p>
 */
@Service
public class StudentArchiveServiceImpl implements StudentArchiveService {

    private static final int FIRST_PAGE_SIZE = 10;

    private final StudentMapper studentMapper;
    private final SysRoleMapper sysRoleMapper;
    private final StudentTagService studentTagService;
    private final ScheduleMapper scheduleMapper;
    private final GrowthProfileService growthProfileService;
    private final StudentActivityService studentActivityService;
    private final EvaluationService evaluationService;

    public StudentArchiveServiceImpl(StudentMapper studentMapper,
                                     SysRoleMapper sysRoleMapper,
                                     StudentTagService studentTagService,
                                     ScheduleMapper scheduleMapper,
                                     GrowthProfileService growthProfileService,
                                     StudentActivityService studentActivityService,
                                     EvaluationService evaluationService) {
        this.studentMapper = studentMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.studentTagService = studentTagService;
        this.scheduleMapper = scheduleMapper;
        this.growthProfileService = growthProfileService;
        this.studentActivityService = studentActivityService;
        this.evaluationService = evaluationService;
    }

    @Override
    public StudentArchiveVO getProfile(Long studentId, Integer year) {
        StudentVO student = requireStudent(studentId);

        StudentArchiveVO vo = new StudentArchiveVO();
        vo.setBasic(toBasic(student));
        vo.setAccount(toAccount(student));
        if (com.xingong.activitymanage.common.security.SecurityUtils.hasRole("ADMIN")) return vo;
        vo.setTags(loadTags(studentId));
        vo.setSchedule(loadSchedule(studentId));
        vo.setGrowth(growthProfileService.getProfileForStudent(student, year));
        vo.setActivities(studentActivityService.pageForStudent(studentId, firstActivityQuery()));
        vo.setEvaluations(evaluationService.pageByStudent(studentId, firstPage()));
        return vo;
    }

    @Override
    public PageResult<StudentActivityVO> pageActivities(Long studentId, StudentActivityQuery query) {
        if (com.xingong.activitymanage.common.security.SecurityUtils.hasRole("ADMIN"))
            throw new com.xingong.activitymanage.common.exception.BusinessException(403, "平台账号管理不包含学生活动及评价记录");
        requireStudent(studentId);
        return studentActivityService.pageForStudent(studentId, query);
    }

    @Override
    public PageResult<EvaluationVO> pageEvaluations(Long studentId, PageQuery query) {
        if (com.xingong.activitymanage.common.security.SecurityUtils.hasRole("ADMIN"))
            throw new com.xingong.activitymanage.common.exception.BusinessException(403, "平台账号管理不包含学生活动及评价记录");
        requireStudent(studentId);
        return evaluationService.pageByStudent(studentId, query);
    }

    // ---------- 分区装配 ----------

    private StudentVO requireStudent(Long studentId) {
        StudentVO student = studentId == null ? null : studentMapper.selectStudentById(studentId);
        if (student == null) {
            throw new BusinessException("学生不存在");
        }
        return student;
    }

    private StudentBasicVO toBasic(StudentVO student) {
        StudentBasicVO basic = new StudentBasicVO();
        basic.setId(student.getId());
        basic.setStudentNo(student.getStudentNo());
        basic.setRealName(student.getRealName());
        basic.setPhone(student.getPhone());
        basic.setOrganizationId(student.getOrganizationId());
        basic.setOrganizationName(student.getOrganizationName());
        basic.setOrganizationCode(student.getOrganizationCode());
        basic.setOrganizationType(student.getOrganizationType());
        basic.setCollegeId(student.getCollegeId());
        basic.setCollegeName(student.getCollegeName());
        basic.setDepartmentId(student.getDepartmentId());
        basic.setDepartmentName(student.getDepartmentName());
        basic.setMajorName(student.getMajorName());
        basic.setGradeName(student.getGradeName());
        basic.setClassName(student.getClassName());
        basic.setUserStatus(student.getUserStatus());
        basic.setUserCreateTime(student.getUserCreateTime());
        basic.setStudentCreateTime(student.getStudentCreateTime());
        return basic;
    }

    private StudentAccountVO toAccount(StudentVO student) {
        List<SysRole> roles = safeList(sysRoleMapper.selectRolesByUserId(student.getUserId()));
        List<String> roleCodes = new ArrayList<>();
        List<String> roleNames = new ArrayList<>();
        boolean studentRole = false;
        for (SysRole role : roles) {
            if (role == null) {
                continue;
            }
            roleCodes.add(role.getRoleCode());
            roleNames.add(role.getRoleName());
            if (Constants.ROLE_STUDENT.equals(role.getRoleCode())) {
                studentRole = true;
            }
        }

        boolean usernameMatches = student.getUsername() != null
                && student.getStudentNo() != null
                && student.getUsername().equals(student.getStudentNo());

        List<String> anomalies = new ArrayList<>();
        if (!usernameMatches) {
            anomalies.add("登录账号与学号不一致");
        }
        if (!studentRole) {
            anomalies.add("账号缺少学生角色");
        }

        StudentAccountVO account = new StudentAccountVO();
        account.setUserId(student.getUserId());
        account.setUsername(student.getUsername());
        account.setRoleCodes(roleCodes);
        account.setRoleNames(roleNames);
        account.setStudentRole(studentRole);
        account.setUserStatus(student.getUserStatus());
        account.setMustChangePassword(Integer.valueOf(1).equals(student.getMustChangePassword()));
        account.setUsernameMatchesStudentNo(usernameMatches);
        account.setAnomalies(anomalies);
        return account;
    }

    private StudentTagVO loadTags(Long studentId) {
        StudentTagVO tags = new StudentTagVO();
        List<TagVO> interest = studentTagService.listTagsOf(studentId, TagType.INTEREST);
        List<TagVO> skill = studentTagService.listTagsOf(studentId, TagType.SKILL);
        tags.setInterestTags(interest == null ? Collections.emptyList() : interest);
        tags.setSkillTags(skill == null ? Collections.emptyList() : skill);
        return tags;
    }

    private StudentScheduleVO loadSchedule(Long studentId) {
        List<ScheduleCourse> courses = safeList(scheduleMapper.selectCoursesByStudentId(studentId));
        ScheduleImport latest = scheduleMapper.selectLatestImportByStudentId(studentId);

        StudentScheduleVO schedule = new StudentScheduleVO();
        schedule.setImported(latest != null || !courses.isEmpty());
        schedule.setImportStatus(latest == null ? null : latest.getImportStatus());
        schedule.setImportedAt(latest == null ? null : latest.getCreateTime());
        schedule.setCourseCount(courses.size());
        schedule.setCourses(courses);
        return schedule;
    }

    private StudentActivityQuery firstActivityQuery() {
        StudentActivityQuery query = new StudentActivityQuery();
        query.setPageNum(1);
        query.setPageSize(FIRST_PAGE_SIZE);
        return query;
    }

    private PageQuery firstPage() {
        PageQuery query = new PageQuery();
        query.setPageNum(1);
        query.setPageSize(FIRST_PAGE_SIZE);
        return query;
    }

    private <T> List<T> safeList(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }
}
