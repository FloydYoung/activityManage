package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.AttendanceQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.Attendance;
import com.xingong.activitymanage.activity.entity.Registration;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.AttendanceMapper;
import com.xingong.activitymanage.activity.mapper.RegistrationMapper;
import com.xingong.activitymanage.activity.service.AttendanceService;
import com.xingong.activitymanage.activity.vo.AttendanceCandidateVO;
import com.xingong.activitymanage.activity.vo.AttendanceStatsVO;
import com.xingong.activitymanage.activity.vo.AttendanceVO;
import com.xingong.activitymanage.activity.vo.MyAttendanceVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 活动签到服务实现
 *
 * <p>签到模式为「活动负责人代签到」（UC-14）：负责人按学号/姓名搜索本活动有效报名学生，
 * 确认后由系统写入签到记录，attendance.operator_id 记录代签操作人（负责人）。</p>
 */
@Service
public class AttendanceServiceImpl implements AttendanceService {

    private static final int REGISTRATION_REGISTERED = 1;

    private final AttendanceMapper attendanceMapper;
    private final ActivityMapper activityMapper;
    private final RegistrationMapper registrationMapper;
    private final StudentMapper studentMapper;

    public AttendanceServiceImpl(AttendanceMapper attendanceMapper,
                                 ActivityMapper activityMapper,
                                 RegistrationMapper registrationMapper,
                                 StudentMapper studentMapper) {
        this.attendanceMapper = attendanceMapper;
        this.activityMapper = activityMapper;
        this.registrationMapper = registrationMapper;
        this.studentMapper = studentMapper;
    }

    @Override
    public List<AttendanceCandidateVO> listCandidates(Long activityId, String keyword) {
        requireWritable(activityId, "无权查看该活动签到名单");
        return attendanceMapper.selectCandidates(activityId, keyword);
    }

    @Override
    @Transactional
    public void manualSignIn(Long activityId, Long registrationId) {
        // 1. 权限：管理员不受限；负责人仅可操作自己创建的活动
        Activity activity = requireWritable(activityId, "无权操作该活动签到");
        // 2. 活动状态：仅已发布(2)/进行中(3)允许签到
        if (activity.getStatus() == null
                || (activity.getStatus() != ActivityStatus.PUBLISHED
                && activity.getStatus() != ActivityStatus.IN_PROGRESS)) {
            throw new BusinessException("当前活动暂不可签到");
        }
        // 3. 签到时间窗口：start_time <= now <= end_time
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startTime = activity.getStartTime();
        LocalDateTime endTime = activity.getEndTime();
        if (startTime == null || endTime == null) {
            throw new BusinessException("活动时间未设置，无法签到");
        }
        if (now.isBefore(startTime)) {
            throw new BusinessException("活动尚未开始，无法签到");
        }
        if (now.isAfter(endTime)) {
            throw new BusinessException("活动已结束，无法签到");
        }
        // 4. 报名记录：必须属于该活动且有效（status=1）
        Registration registration = registrationMapper.selectById(registrationId);
        if (registration == null || !Objects.equals(registration.getActivityId(), activityId)) {
            throw new BusinessException("报名记录不存在");
        }
        if (registration.getStatus() == null || registration.getStatus() != REGISTRATION_REGISTERED) {
            throw new BusinessException("该学生报名已取消，无法签到");
        }
        // 5. 是否已签到（唯一约束兜底，Service 层提前判断）
        if (attendanceMapper.selectByRegistrationId(registrationId) != null) {
            throw new BusinessException("该学生已签到");
        }
        // 6. 落库。uk_registration_id 唯一约束兜底并发：并发代签同一报名记录时，
        //    此处会抛 DuplicateKeyException，转成业务异常「该学生已签到」，保证「1 成功 1 失败」确定性。
        Attendance attendance = new Attendance();
        attendance.setRegistrationId(registrationId);
        attendance.setOperatorId(SecurityUtils.getUserId());
        try {
            attendanceMapper.insert(attendance);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("该学生已签到");
        }
    }

    @Override
    public MyAttendanceVO getMy(Long activityId) {
        StudentVO student = requireCurrentStudent();
        Registration registration = registrationMapper.selectByActivityAndStudent(activityId, student.getId());
        MyAttendanceVO vo = new MyAttendanceVO();
        vo.setActivityId(activityId);
        if (registration == null) {
            return vo;
        }
        Attendance attendance = attendanceMapper.selectByRegistrationId(registration.getId());
        if (attendance != null) {
            vo.setCheckTime(attendance.getCheckTime());
        }
        return vo;
    }

    @Override
    public PageResult<AttendanceVO> page(AttendanceQuery query) {
        requireWritable(query.getActivityId(), "无权查看该活动签到名单");
        List<AttendanceVO> list = attendanceMapper.selectAttendanceList(query.getActivityId(),
                query.getOffset(), query.getPageSize());
        long total = attendanceMapper.countAttendance(query.getActivityId());
        return PageResult.of(list, total);
    }

    @Override
    public AttendanceStatsVO stats(Long activityId) {
        requireWritable(activityId, "无权查看该活动签到统计");
        long registered = registrationMapper.countValidRegistration(activityId);
        long signed = attendanceMapper.countAttendance(activityId);
        AttendanceStatsVO vo = new AttendanceStatsVO();
        vo.setRegistered(registered);
        vo.setSigned(signed);
        vo.setUnsigned(registered - signed);
        return vo;
    }

    // ---------- 内部工具 ----------

    private Activity requireActivityExists(Long activityId) {
        Activity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        return activity;
    }

    /** 写/管理操作：管理员可操作全部；负责人仅可操作自己创建的活动 */
    private Activity requireWritable(Long activityId, String forbiddenMessage) {
        Activity activity = requireActivityExists(activityId);
        if (!SecurityUtils.hasRole(Constants.ROLE_ADMIN)
                && !Objects.equals(activity.getCreatorId(), SecurityUtils.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), forbiddenMessage);
        }
        return activity;
    }

    private StudentVO requireCurrentStudent() {
        Long userId = SecurityUtils.getUserId();
        if (userId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "请先登录");
        }
        StudentVO student = studentMapper.selectByUserId(userId);
        if (student == null) {
            throw new BusinessException("学生信息不存在");
        }
        return student;
    }
}
