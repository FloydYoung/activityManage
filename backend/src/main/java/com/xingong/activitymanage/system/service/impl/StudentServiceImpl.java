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
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

        sysRoleMapper.insertUserRole(user.getId(), studentRoleId);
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

        studentMapper.deleteById(id);
        sysRoleMapper.deleteUserRoleByUserId(student.getUserId());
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
