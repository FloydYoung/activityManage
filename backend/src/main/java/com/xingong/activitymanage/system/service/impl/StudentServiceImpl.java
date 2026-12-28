package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.system.dto.StudentCreateDTO;
import com.xingong.activitymanage.system.dto.StudentQuery;
import com.xingong.activitymanage.system.dto.StudentUpdateDTO;
import com.xingong.activitymanage.system.entity.Student;
import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.mapper.StudentClassMapper;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.StudentService;
import com.xingong.activitymanage.system.vo.StudentConsistencyIssueVO;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 学生服务实现
 */
@Service
public class StudentServiceImpl implements StudentService {

    private final StudentMapper studentMapper;
    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final StudentClassMapper studentClassMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;

    public StudentServiceImpl(StudentMapper studentMapper,
                              SysUserMapper sysUserMapper,
                              SysRoleMapper sysRoleMapper,
                              StudentClassMapper studentClassMapper,
                              PasswordEncoder passwordEncoder,
                              AuthService authService) {
        this.studentMapper = studentMapper;
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.studentClassMapper = studentClassMapper;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
    }

    @Override
    public PageResult<StudentVO> page(StudentQuery query) {
        List<StudentVO> list = studentMapper.selectStudentList(query);
        long total = studentMapper.countStudent(query);
        return PageResult.of(list, total);
    }

    @Override
    public StudentVO getById(Long id) {
        StudentVO vo = studentMapper.selectStudentById(id);
        if (vo == null) {
            throw new BusinessException("学生不存在");
        }
        return vo;
    }

    @Override
    @Transactional
    public Long create(StudentCreateDTO dto) {
        return createInternal(dto);
    }

    @Override
    @Transactional
    public Long createImported(StudentCreateDTO dto) {
        Long studentId = createInternal(dto);
        Student student = studentMapper.selectById(studentId);
        if (student == null) {
            throw new BusinessException("学生档案创建失败");
        }
        // 标记与账号/档案处于同一事务：Redis 标记失败会回滚本次创建
        authService.markPasswordChangeRequired(student.getUserId());
        return studentId;
    }

    private Long createInternal(StudentCreateDTO dto) {
        Long studentRoleId = findRoleId(Constants.ROLE_STUDENT);
        if (studentRoleId == null) {
            throw new BusinessException("系统缺少学生角色配置");
        }
        if (sysUserMapper.selectByUsername(dto.getUsername()) != null) {
            throw new BusinessException("登录账号已存在");
        }
        if (studentMapper.countByStudentNo(dto.getStudentNo(), null) > 0) {
            throw new BusinessException("学号已存在");
        }
        if (studentClassMapper.selectById(dto.getClassId()) == null) {
            throw new BusinessException("所属班级不存在");
        }

        SysUser user = new SysUser();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRealName(dto.getRealName());
        user.setPhone(dto.getPhone());
        user.setEmail(dto.getEmail());
        user.setStatus(Constants.USER_STATUS_ENABLED);
        sysUserMapper.insert(user);

        Student student = new Student();
        student.setUserId(user.getId());
        student.setStudentNo(dto.getStudentNo());
        student.setClassId(dto.getClassId());
        studentMapper.insert(student);

        sysRoleMapper.addLogged(user.getId(),studentRoleId);
        return student.getId();
    }

    @Override
    @Transactional
    public void update(Long id, StudentUpdateDTO dto) {
        Student student = studentMapper.selectById(id);
        if (student == null) {
            throw new BusinessException("学生不存在");
        }
        if (studentMapper.countByStudentNo(dto.getStudentNo(), id) > 0) {
            throw new BusinessException("学号已存在");
        }
        if (studentClassMapper.selectById(dto.getClassId()) == null) {
            throw new BusinessException("所属班级不存在");
        }

        Student update = new Student();
        update.setId(id);
        update.setStudentNo(dto.getStudentNo());
        update.setClassId(dto.getClassId());
        studentMapper.update(update);

        SysUser user = new SysUser();
        user.setId(student.getUserId());
        user.setRealName(dto.getRealName());
        user.setPhone(dto.getPhone());
        user.setEmail(dto.getEmail());
        sysUserMapper.update(user);

        authService.invalidateTokens(student.getUserId());
    }

    @Override
    public List<StudentConsistencyIssueVO> checkConsistency() {
        List<StudentConsistencyIssueVO> issues = new ArrayList<>();
        issues.addAll(studentMapper.selectStudentRoleWithoutStudent());
        issues.addAll(studentMapper.selectStudentsWithoutUser());
        issues.addAll(studentMapper.selectStudentsWithoutStudentRole());
        issues.addAll(studentMapper.selectUsernameMismatch());
        issues.addAll(studentMapper.selectDuplicateStudentNo());
        for (StudentConsistencyIssueVO issue : issues) {
            issue.setIssueName(issueName(issue.getIssueType()));
        }
        return issues;
    }

    private String issueName(String issueType) {
        if (issueType == null) {
            return "未知异常";
        }
        return switch (issueType) {
            case "STUDENT_ROLE_WITHOUT_STUDENT" -> "有学生角色无学生档案";
            case "STUDENT_WITHOUT_USER" -> "学生档案缺少系统用户";
            case "STUDENT_WITHOUT_STUDENT_ROLE" -> "学生档案缺少学生角色";
            case "USERNAME_MISMATCH" -> "登录账号与学号不一致";
            case "DUPLICATE_STUDENT_NO" -> "学号重复";
            default -> "未知异常";
        };
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Student student = studentMapper.selectById(id);
        if (student == null) {
            throw new BusinessException("学生不存在");
        }
        List<String> refs = studentMapper.checkRefs(id);
        if (refs != null && !refs.isEmpty()) {
            throw new BusinessException("该学生存在报名/课表/标签等业务数据，无法删除");
        }
        List<String> userRefs = sysUserMapper.checkRefs(student.getUserId());
        if (userRefs != null && userRefs.stream().anyMatch(r -> !"student".equals(r))) {
            throw new BusinessException("该学生关联的用户存在其他业务数据，无法删除");
        }

        sysRoleMapper.protectAdministrator(student.getUserId());
        studentMapper.deleteById(id);
        sysRoleMapper.removeAllLogged(student.getUserId());
        sysUserMapper.deleteById(student.getUserId());
        authService.invalidateTokens(student.getUserId());
    }

    private Long findRoleId(String roleCode) {
        for (SysRole role : sysRoleMapper.selectAll()) {
            if (roleCode.equals(role.getRoleCode())) {
                return role.getId();
            }
        }
        return null;
    }
}
