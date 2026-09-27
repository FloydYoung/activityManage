package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.Registration;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.RegistrationMapper;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.vo.ConflictCheckVO;
import com.xingong.activitymanage.activity.vo.ConflictVO;
import com.xingong.activitymanage.activity.vo.MyRegistrationVO;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.schedule.entity.ScheduleCourse;
import com.xingong.activitymanage.schedule.mapper.ScheduleMapper;
import com.xingong.activitymanage.schedule.util.SemesterCalendar;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 活动报名服务实现（基础报名/取消/查询 + Phase 9.2 报名资格校验，不含并发控制）
 */
@Service
public class RegistrationServiceImpl implements RegistrationService {

    /** 报名状态：已报名 */
    private static final int STATUS_REGISTERED = 1;
    /** 报名状态：已取消 */
    private static final int STATUS_CANCELLED = 0;

    /** 冲突明细中的时间格式 */
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 星期文案（下标即 weekday，0 占位） */
    private static final String[] WEEKDAY_NAMES = {"", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"};

    private final RegistrationMapper registrationMapper;
    private final ActivityMapper activityMapper;
    private final StudentMapper studentMapper;
    private final ScheduleMapper scheduleMapper;

    public RegistrationServiceImpl(RegistrationMapper registrationMapper,
                                   ActivityMapper activityMapper,
                                   StudentMapper studentMapper,
                                   ScheduleMapper scheduleMapper) {
        this.registrationMapper = registrationMapper;
        this.activityMapper = activityMapper;
        this.studentMapper = studentMapper;
        this.scheduleMapper = scheduleMapper;
    }

    @Override
    @Transactional
    public void register(Long activityId) {
        // 1. 先以 FOR UPDATE 锁定活动父行（当前读），串行化本活动报名，锁持有到事务结束。
        //    必须放在任何一致性读之前：否则首个一致性读会提前建立 REPEATABLE READ 快照，
        //    后续 countValidRegistration 将读到过期人数快照，导致并发超额。
        Activity activity = requireActivityExistsForUpdate(activityId);
        // 2. 学生身份（JWT → student，首个一致性读，快照建立在持锁之后，人数统计为最新已提交数据）
        StudentVO student = getCurrentStudent();
        Long studentId = student.getId();
        // 3. 活动状态（仅已发布/进行中可报名）
        checkActivityStatus(activity);
        // 4. 报名时间窗
        checkSignupTime(activity);
        // 5. 是否已报名（status=1 拒绝；status=0 走恢复流程并重新校验资格）
        Registration existing = registrationMapper.selectByActivityAndStudent(activityId, studentId);
        if (existing != null && existing.getStatus() == STATUS_REGISTERED) {
            throw new BusinessException("您已经报名该活动");
        }
        // 6. 资格校验（专业/年级/班级/技能）
        checkQualifications(activityId, student, studentId);
        // 7. 课程时间冲突
        checkCourseConflict(studentId, activity);
        // 8. 已报名活动时间冲突
        checkRegisteredActivityConflict(studentId, activity);
        // 9. 人数上限
        checkCapacity(activity);
        // 10. 落库：无记录插入 / 已取消恢复（不重新 INSERT）
        if (existing == null) {
            Registration reg = new Registration();
            reg.setActivityId(activityId);
            reg.setStudentId(studentId);
            reg.setStatus(STATUS_REGISTERED);
            registrationMapper.insert(reg);
        } else {
            registrationMapper.restore(existing.getId());
        }
    }

    @Override
    @Transactional
    public void cancel(Long activityId) {
        requireActivityExists(activityId);
        Long studentId = getCurrentStudent().getId();

        Registration existing = registrationMapper.selectByActivityAndStudent(activityId, studentId);
        if (existing == null) {
            throw new BusinessException("您尚未报名该活动");
        }
        if (existing.getStatus() == STATUS_CANCELLED) {
            throw new BusinessException("您已经取消报名");
        }
        registrationMapper.cancel(existing.getId());
    }

    @Override
    public MyRegistrationVO getMy(Long activityId) {
        requireActivityExists(activityId);
        Long studentId = getCurrentStudent().getId();

        Registration existing = registrationMapper.selectByActivityAndStudent(activityId, studentId);
        MyRegistrationVO vo = new MyRegistrationVO();
        vo.setActivityId(activityId);
        if (existing == null) {
            vo.setStatus(null);
            return vo;
        }
        vo.setStatus(existing.getStatus());
        vo.setRegisterTime(existing.getCreateTime());
        vo.setCancelTime(existing.getCancelTime());
        return vo;
    }

    @Override
    public ConflictCheckVO checkConflict(Long activityId) {
        Activity activity = requireActivityExists(activityId);
        StudentVO student = getCurrentStudent();
        Long studentId = student.getId();

        List<ScheduleCourse> courses = scheduleMapper.selectCoursesByStudentId(studentId);
        boolean hasSchedule = courses != null && !courses.isEmpty();

        ConflictCheckVO vo = new ConflictCheckVO();
        vo.setHasSchedule(hasSchedule);
        vo.setConflicts(findTimeConflicts(activity, studentId));
        return vo;
    }

    // ---------- 可复用公共能力（供推荐等模块复用，口径与报名完全一致） ----------

    @Override
    public StudentVO getCurrentStudent() {
        Long userId = SecurityUtils.getUserId();
        StudentVO student = studentMapper.selectByUserId(userId);
        if (student == null) {
            throw new BusinessException("学生信息不存在");
        }
        return student;
    }

    @Override
    public List<String> findRegistrationBlockers(Activity activity, StudentVO student) {
        List<String> blockers = new ArrayList<>(signupTimeFailures(activity));
        blockers.addAll(qualificationFailures(activity.getId(), student, student.getId()));
        return blockers;
    }

    @Override
    public List<ConflictVO> findTimeConflicts(Activity activity, Long studentId) {
        List<ConflictVO> conflicts =
                new ArrayList<>(detectCourseConflicts(activity, scheduleMapper.selectCoursesByStudentId(studentId)));
        conflicts.addAll(detectRegisteredActivityConflicts(activity, studentId));
        return conflicts;
    }

    @Override
    public PageResult<RegistrationVO> page(RegistrationQuery query) {
        Activity activity = requireActivityExists(query.getActivityId());
        // 所有权校验：管理员不受限；负责人仅可查看自己创建的活动
        if (!SecurityUtils.hasRole(Constants.ROLE_ADMIN)
                && !Objects.equals(activity.getCreatorId(), SecurityUtils.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动报名名单");
        }

        List<RegistrationVO> list = registrationMapper.selectRegistrationList(query);
        long total = registrationMapper.countRegistration(query);
        return PageResult.of(list, total);
    }

    // ---------- 报名资格校验 ----------

    /** 活动状态：仅已发布(2)/进行中(3)允许报名 */
    private void checkActivityStatus(Activity activity) {
        int status = activity.getStatus();
        if (status != ActivityStatus.PUBLISHED && status != ActivityStatus.IN_PROGRESS) {
            throw new BusinessException("当前活动暂不可报名");
        }
    }

    /** 报名时间窗：signup_start_time <= now <= signup_end_time */
    private void checkSignupTime(Activity activity) {
        List<String> failures = signupTimeFailures(activity);
        if (!failures.isEmpty()) {
            throw new BusinessException(failures.get(0));
        }
    }

    /**
     * 报名时间窗未满足的原因（按「尚未开始 → 已结束」顺序），满足则返回空集合。
     * 抽为纯查询方法以便推荐模块复用同一口径。
     */
    private List<String> signupTimeFailures(Activity activity) {
        List<String> failures = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime signupStart = activity.getSignupStartTime();
        LocalDateTime signupEnd = activity.getSignupEndTime();
        if (signupStart != null && now.isBefore(signupStart)) {
            failures.add("当前尚未到报名时间");
        }
        if (signupEnd != null && now.isAfter(signupEnd)) {
            failures.add("当前报名时间已结束");
        }
        return failures;
    }

    /** 资格校验：专业/年级/班级为「允许集合」（满足其一）；技能为「必须全部满足」 */
    private void checkQualifications(Long activityId, StudentVO student, Long studentId) {
        List<String> failures = qualificationFailures(activityId, student, studentId);
        if (!failures.isEmpty()) {
            throw new BusinessException(failures.get(0));
        }
    }

    /**
     * 资格未满足的原因（按 专业 → 年级 → 班级 → 技能 顺序），满足则返回空集合。
     * 抽为纯查询方法以便推荐模块复用同一口径（首项即原先抛出的那条提示，行为不变）。
     */
    private List<String> qualificationFailures(Long activityId, StudentVO student, Long studentId) {
        List<String> failures = new ArrayList<>();
        // 专业
        List<Long> majorIds = activityMapper.selectMajorConditionIds(activityId);
        if (!majorIds.isEmpty() && !majorIds.contains(student.getMajorId())) {
            failures.add("你的专业不符合该活动报名要求");
        }
        // 年级
        List<Long> gradeIds = activityMapper.selectGradeConditionIds(activityId);
        if (!gradeIds.isEmpty() && !gradeIds.contains(student.getGradeId())) {
            failures.add("你的年级不符合该活动报名要求");
        }
        // 班级
        List<Long> classIds = activityMapper.selectClassConditionIds(activityId);
        if (!classIds.isEmpty() && !classIds.contains(student.getClassId())) {
            failures.add("你的班级不符合该活动报名要求");
        }
        // 技能：所有配置的技能标签都必须具备
        List<Long> skillIds = activityMapper.selectSkillConditionIds(activityId);
        if (!skillIds.isEmpty()) {
            Set<Long> studentSkillTagIds = new HashSet<>(registrationMapper.selectStudentSkillTagIds(studentId));
            for (Long required : skillIds) {
                if (!studentSkillTagIds.contains(required)) {
                    failures.add("你的技能条件不符合该活动报名要求");
                    break;
                }
            }
        }
        return failures;
    }

    /** 人数上限：0 不限；有效报名人数（status=1）达到上限则拒绝 */
    private void checkCapacity(Activity activity) {
        Integer max = activity.getMaxParticipants();
        if (max == null || max <= ActivityStatus.MAX_PARTICIPANTS_UNLIMITED) {
            return;
        }
        long validCount = registrationMapper.countValidRegistration(activity.getId());
        if (validCount >= max) {
            throw new BusinessException("该活动报名人数已满");
        }
    }

    /** 课程时间冲突：活动绝对时间与当前学生课表（星期+周次+节次）比对，不用 <= / >= 判断边界（报名时快速失败） */
    private void checkCourseConflict(Long studentId, Activity activity) {
        List<ConflictVO> conflicts = detectCourseConflicts(activity, scheduleMapper.selectCoursesByStudentId(studentId));
        if (!conflicts.isEmpty()) {
            throw new BusinessException(conflicts.get(0).getMessage());
        }
    }

    /** 已报名活动时间冲突：与其他有效报名（status=1，排除当前活动）的活动时间区间重叠（报名时快速失败） */
    private void checkRegisteredActivityConflict(Long studentId, Activity activity) {
        List<ConflictVO> conflicts = detectRegisteredActivityConflicts(activity, studentId);
        if (!conflicts.isEmpty()) {
            throw new BusinessException(conflicts.get(0).getMessage());
        }
    }

    /**
     * 检测活动时间与课表课程的冲突（纯计算，不抛异常）。
     *
     * <p>按课表返回顺序遍历，首个冲突即报名接口原先抛出的那个，故 {@link #checkCourseConflict}
     * 取首项即可保持与既有行为完全一致。</p>
     */
    private List<ConflictVO> detectCourseConflicts(Activity activity, List<ScheduleCourse> courses) {
        List<ConflictVO> conflicts = new ArrayList<>();
        if (activity.getStartTime() == null || activity.getEndTime() == null) {
            return conflicts;
        }
        if (courses == null || courses.isEmpty()) {
            return conflicts;
        }
        LocalDate activityDate = activity.getStartTime().toLocalDate();
        int weekday = SemesterCalendar.weekdayOf(activityDate);
        int week = SemesterCalendar.weekOf(activityDate);
        for (ScheduleCourse course : courses) {
            if (course.getWeekday() == null || course.getWeekday() != weekday) {
                continue;
            }
            if (!SemesterCalendar.weekContains(course.getWeekType(), course.getStartWeek(), course.getEndWeek(), week)) {
                continue;
            }
            LocalDateTime courseStart = activityDate.atTime(SemesterCalendar.sectionStart(course.getStartSection()));
            LocalDateTime courseEnd = activityDate.atTime(SemesterCalendar.sectionEnd(course.getEndSection()));
            if (courseStart.isBefore(activity.getEndTime()) && courseEnd.isAfter(activity.getStartTime())) {
                conflicts.add(new ConflictVO(ConflictVO.TYPE_COURSE, course.getCourseName(),
                        courseDetail(course), "活动时间与课程《" + course.getCourseName() + "》存在冲突"));
            }
        }
        return conflicts;
    }

    /** 检测活动时间与已报名活动的冲突（纯计算，不抛异常） */
    private List<ConflictVO> detectRegisteredActivityConflicts(Activity activity, Long studentId) {
        List<ConflictVO> conflicts = new ArrayList<>();
        if (activity.getStartTime() == null || activity.getEndTime() == null) {
            return conflicts;
        }
        List<Activity> others = activityMapper.selectRegisteredByStudent(studentId, activity.getId());
        if (others == null || others.isEmpty()) {
            return conflicts;
        }
        for (Activity other : others) {
            if (other.getStartTime() == null || other.getEndTime() == null) {
                continue;
            }
            if (other.getStartTime().isBefore(activity.getEndTime())
                    && other.getEndTime().isAfter(activity.getStartTime())) {
                String detail = TIME_FORMAT.format(other.getStartTime()) + " ~ " + TIME_FORMAT.format(other.getEndTime());
                conflicts.add(new ConflictVO(ConflictVO.TYPE_ACTIVITY, other.getActivityName(), detail,
                        "活动时间与已报名活动《" + other.getActivityName() + "》存在冲突"));
            }
        }
        return conflicts;
    }

    /** 课程冲突明细：星期一 第1-4节 · 教室 */
    private String courseDetail(ScheduleCourse course) {
        int weekday = course.getWeekday() == null ? 0 : course.getWeekday();
        String weekdayText = weekday >= 1 && weekday <= 7 ? WEEKDAY_NAMES[weekday] : "星期" + weekday;
        StringBuilder sb = new StringBuilder(weekdayText)
                .append(" 第").append(course.getStartSection()).append("-").append(course.getEndSection()).append("节");
        if (course.getClassroom() != null && !course.getClassroom().isEmpty()) {
            sb.append(" · ").append(course.getClassroom());
        }
        return sb.toString();
    }

    // ---------- 内部工具 ----------

    /** 校验活动存在，返回活动实体（供状态/时间/人数判断使用） */
    private Activity requireActivityExists(Long activityId) {
        Activity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        return activity;
    }

    /**
     * 校验活动存在并以 FOR UPDATE 锁定活动父行（当前读）。
     * 后续流程（状态/时间/资格/冲突/人数/落库）均使用此锁定后的 Activity，
     * 行 X 锁持有到事务提交或回滚，从而把本活动的「查人数 → 判断 → insert」串行化。
     */
    private Activity requireActivityExistsForUpdate(Long activityId) {
        Activity activity = activityMapper.selectByIdForUpdate(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        return activity;
    }

}
