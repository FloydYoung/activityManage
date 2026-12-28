package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.AttendanceQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityChangeLog;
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
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import com.xingong.activitymanage.activity.service.AttendanceSessionService;

/**
 * 活动签到服务实现
 *
 * <p>签到模式为「活动负责人代签到」（UC-14）：负责人按学号/姓名搜索本活动有效报名学生，
 * 确认后由系统写入签到记录，attendance.operator_id 记录代签操作人（负责人）。</p>
 */
@Service
public class AttendanceServiceImpl implements AttendanceService {

    /** 导出批次大小：避免一次性把大名单全部读入数据库结果集 */
    private static final int EXPORT_BATCH_SIZE = 1000;

    private static final int REGISTRATION_REGISTERED = 1;
    private static final int REGISTRATION_PENDING_CONFIRM = 2;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AttendanceMapper attendanceMapper;
    private final ActivityMapper activityMapper;
    private final ActivityOrganizationService organizations;
    private final RegistrationMapper registrationMapper;
    private final StudentMapper studentMapper;
    private final AttendanceSessionService sessions;
    private final org.springframework.jdbc.core.JdbcTemplate db;

    public AttendanceServiceImpl(AttendanceMapper attendanceMapper,
                                 ActivityMapper activityMapper, ActivityOrganizationService organizations,
                                 RegistrationMapper registrationMapper,
                                 StudentMapper studentMapper, AttendanceSessionService sessions,
                                 org.springframework.jdbc.core.JdbcTemplate db) {
        this.sessions=sessions;
        this.db=db;
        this.attendanceMapper = attendanceMapper;
        this.activityMapper = activityMapper;
        this.organizations = organizations;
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
    public void manualSignIn(Long activityId, Long registrationId, String reason) {
        // 1. 权限：管理员不受限；负责人仅可操作自己创建的活动。
        //    锁定活动行，避免签到与取消/归档并发时基于过期状态写入签到记录。
        Activity activity = requireWritableForUpdate(activityId, "无权操作该活动签到");
        // 2. 活动状态：已发布(2)/进行中(3)/已结束(4)允许签到（结束后可补签）；已取消/已归档严禁签到
        if (activity.getStatus() == null
                || (activity.getStatus() != ActivityStatus.PUBLISHED
                && activity.getStatus() != ActivityStatus.IN_PROGRESS
                && activity.getStatus() != ActivityStatus.ENDED)) {
            throw new BusinessException("当前活动暂不可签到");
        }
        // 3. 签到时间：开始前禁止；结束后允许补签（直到活动归档）
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startTime = activity.getStartTime();
        if (startTime == null) {
            throw new BusinessException("活动时间未设置，无法签到");
        }
        if (now.isBefore(startTime)) {
            throw new BusinessException("活动尚未开始，无法签到");
        }
        // 4. 报名记录：必须属于该活动且有效（status=1）
        Registration registration = registrationMapper.selectById(registrationId);
        if (registration == null || !Objects.equals(registration.getActivityId(), activityId)) {
            throw new BusinessException("报名记录不存在");
        }
        if (registration.getStatus() != null && registration.getStatus() == REGISTRATION_PENDING_CONFIRM) {
            throw new BusinessException("该学生报名待确认，无法签到");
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
            sessions.audit(registrationId,null,"MANUAL_CHECK_IN",reason);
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
            Activity a=requireActivityExists(activityId);
            vo.checkoutTime=attendance.checkoutTime;
            vo.participation=AttendanceSessionService.participation(a,true,attendance.checkoutTime!=null,LocalDateTime.now());
            vo.completed=AttendanceSessionService.effective(a,Integer.valueOf(1).equals(registration.getStatus()),true,attendance.checkoutTime!=null);
            vo.needsCheckout=!vo.completed && "等待签退".equals(vo.participation);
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

    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.activity.service.ScopedActivityQueries scoped;

    @Override
    public AttendanceStatsVO stats(Long activityId) {
        var login=SecurityUtils.getLoginUser();
        Activity a;
        if(login!=null && com.xingong.activitymanage.common.security.DynamicAccess.custom(login.activeWorkspace)){
            scoped.require("attendance:view",activityId);
            a=requireActivityExists(activityId);
        }else a=requireWritable(activityId, "无权查看该活动签到统计");
        return db.queryForObject("""
            select count(*) registered,count(t.id) signed_count,count(t.checkout_time) checked_out,
              count(case when t.check_method='MANUAL' or t.checkout_method='MANUAL' then 1 end) manual_count,
              count(case when t.check_method='QR' then 1 end) scanned
            from registration r left join attendance t on t.registration_id=r.id
            where r.activity_id=? and r.status=1
            """,(rs,i)->{
            var vo=new AttendanceStatsVO();
            long registered=rs.getLong("registered"), signed=rs.getLong("signed_count");
            vo.setRegistered(registered);
            vo.setSigned(signed);
            vo.setUnsigned(registered-signed);
            vo.setRate(percent(signed,registered));
            vo.attendanceMode=a.getAttendanceMode();
            vo.manual=rs.getLong("manual_count");
            vo.scanned=rs.getLong("scanned");
            vo.completed=signed;
            if ("CHECK_IN_OUT".equals(vo.attendanceMode)) {
                vo.checkedOut=rs.getLong("checked_out");
                vo.completed=vo.checkedOut;
                vo.checkoutRate=percent(vo.checkedOut,signed);
                if (a.getStatus()!=6 && LocalDateTime.now().isBefore(a.getEndTime().plusMinutes(30))
                    && db.queryForObject("select count(*) from activity_attendance_session where activity_id=? and kind='CHECK_OUT' and (closed_at is not null or ends_at<=now())",Integer.class,activityId)==0)
                    vo.waitingCheckout=signed-vo.checkedOut;
                else vo.missingCheckout=signed-vo.checkedOut;
            }
            if (a.getStatus()==5) vo.completed=0;
            vo.completionRate=percent(vo.completed,registered);
            return vo;
        },activityId);
    }

    static BigDecimal percent(long count,long total) {
        return total==0 ? BigDecimal.ZERO.setScale(1) : BigDecimal.valueOf(count)
            .multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(total),2,RoundingMode.HALF_UP);
    }

    @Override
    public List<AttendanceVO> listForExport(Long activityId) {
        requireWritable(activityId, "无权导出该活动签到记录");
        List<AttendanceVO> result = new ArrayList<>();
        int offset = 0;
        while (true) {
            List<AttendanceVO> batch = attendanceMapper.selectAttendanceListForExport(
                    activityId, offset, EXPORT_BATCH_SIZE);
            if (batch.isEmpty()) {
                break;
            }
            result.addAll(batch);
            if (batch.size() < EXPORT_BATCH_SIZE) {
                break;
            }
            offset += batch.size();
        }
        return result;
    }

    @Override
    @Transactional
    public void revokeSignIn(Long activityId, Long registrationId, String reason) {
        Activity activity = requireWritableForUpdate(activityId, "无权操作该活动签到");
        if (reason == null || reason.isBlank()) {
            throw new BusinessException("撤销签到原因不能为空");
        }
        Integer status = activity.getStatus();
        if (status == null || (status != ActivityStatus.PUBLISHED
                && status != ActivityStatus.IN_PROGRESS
                && status != ActivityStatus.ENDED)) {
            throw new BusinessException("当前活动状态不可修正签到");
        }
        Registration registration = registrationMapper.selectById(registrationId);
        if (registration == null || !Objects.equals(registration.getActivityId(), activityId)) {
            throw new BusinessException("报名记录不存在");
        }
        Attendance attendance = attendanceMapper.selectByRegistrationId(registrationId);
        if (attendance == null) {
            throw new BusinessException("该学生尚未签到");
        }
        if (attendance.checkoutTime!=null) throw new BusinessException("请先撤销签退");
        sessions.audit(registrationId,null,"REVOKE_CHECK_IN",reason);
        attendanceMapper.deleteByRegistrationId(registrationId);

        ActivityChangeLog log = new ActivityChangeLog();
        log.setActivityId(activityId);
        log.setBatchNo("C" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        log.setChangeType("ATTENDANCE_CORRECTION");
        log.setFieldName("attendance");
        log.setOldValue("已签到" + (attendance.getCheckTime() == null ? ""
                : "（" + TIME_FORMAT.format(attendance.getCheckTime()) + "）"));
        log.setNewValue("已撤销签到");
        log.setReason(reason == null || reason.isBlank() ? "签到记录修正" : reason);
        log.setOperatorId(SecurityUtils.getUserId());
        activityMapper.insertChangeLog(log);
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
        if (!organizations.isOrganizationAdmin(activity)
                && !organizations.isAuthorizedOwner(activity)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), forbiddenMessage);
        }
        return activity;
    }

    /** 事务内写操作：锁定活动行，防止与取消/归档/延期并发时基于过期状态落库 */
    private Activity requireWritableForUpdate(Long activityId, String forbiddenMessage) {
        Activity activity = activityMapper.selectByIdForUpdate(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        if (!organizations.isOrganizationAdmin(activity)
                && !organizations.isAuthorizedOwner(activity)) {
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
