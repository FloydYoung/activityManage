package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.constant.RegistrationStatus;
import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityChangeLog;
import com.xingong.activitymanage.activity.entity.Registration;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.AttendanceMapper;
import com.xingong.activitymanage.activity.mapper.RegistrationMapper;
import com.xingong.activitymanage.activity.service.ConflictDetector;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.vo.ConflictCheckVO;
import com.xingong.activitymanage.activity.vo.ConflictVO;
import com.xingong.activitymanage.activity.vo.MyRegistrationVO;
import com.xingong.activitymanage.activity.vo.RegistrationStatsVO;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 活动报名服务实现。
 *
 * <p>报名校验统一顺序（需求 §五）：身份 → 活动状态 → 报名时间 → 重复报名 → 资格 →
 * 人数上限 → 时间冲突 → 最终并发检查。每一步失败都返回具体原因。</p>
 */
@Service
public class RegistrationServiceImpl implements RegistrationService {
    /** 调用方已锁定待审核活动；任何异常（含最终容量不足）回滚整个发布事务。 */
    @Override
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void enrollOnPublication(Activity activity) {
        Long id=activity.getId();
        boolean approvedDraft=activity.getStatus()==ActivityStatus.DRAFT && activityMapper.approvedSource(id);
        if (!activity.isForceParticipation() || (!approvedDraft && activity.getStatus()!=ActivityStatus.PENDING)
                || hasEnded(activity) || registrationMapper.invalidTargets(id))
            throw new BusinessException("活动已结束、状态不符或审批范围失效，无法自动报名");
        checkSignupTime(activity);
        enrollEligible(activity);
    }

    @Override
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void enrollAmendment(Activity activity){
        if(!java.util.Set.of(ActivityStatus.PUBLISHED,ActivityStatus.IN_PROGRESS).contains(activity.getStatus()) || hasEnded(activity))
            throw new BusinessException("当前活动不能追加报名");
        enrollEligible(activity);
    }

    // 发布和变更共用活动行锁、学生锁、资格查询及唯一键，已取消的报名也不得覆盖。
    private void enrollEligible(Activity activity){
        Long id=activity.getId();
        if(!activity.isForceParticipation() || registrationMapper.invalidTargets(id))throw new BusinessException("强制参与范围无效");
        long expected=registrationMapper.countValidRegistration(id);
        Integer max=activity.getMaxParticipants();
        long after=0;
        while (true) {
            // 与自主报名保持相同的活动→学生加锁顺序，拿锁后再读已报名活动冲突。
            var batch=registrationMapper.lockCandidates(id,after);
            if (batch.isEmpty()) break;
            after=batch.get(batch.size()-1);
            var ids=registrationMapper.eligibleBatch(id,batch);
            expected+=ids.size();
            if (!ids.isEmpty() && (max==null || max<=0 || expected<=max)
                    && registrationMapper.insertForced(id,ids,STATUS_REGISTERED)!=ids.size())
                throw new BusinessException("自动报名写入不完整，发布已回滚");
        }
        if (max!=null && max>0 && expected>max)
            throw new BusinessException("预计参与人数 "+expected+"，当前活动容量 "+max+"，请调整活动人数后重新发布");
        if (hasEnded(activity)) throw new BusinessException("活动已结束，无法发布");
    }


    /** 导出批次大小：避免一次性把大名单全部读入数据库结果集 */
    private static final int EXPORT_BATCH_SIZE = 1000;

    private static final int STATUS_REGISTERED = RegistrationStatus.REGISTERED;
    private static final int STATUS_CANCELLED = RegistrationStatus.CANCELLED;
    private static final int STATUS_PENDING_CONFIRM = RegistrationStatus.PENDING_CONFIRM;

    private final RegistrationMapper registrationMapper;
    private final ActivityMapper activityMapper;
    private final ActivityOrganizationService organizations;
    private final StudentMapper studentMapper;
    private final AttendanceMapper attendanceMapper;
    private final ConflictDetector conflictDetector;

    public RegistrationServiceImpl(RegistrationMapper registrationMapper,
                                   ActivityMapper activityMapper, ActivityOrganizationService organizations,
                                   StudentMapper studentMapper,
                                   AttendanceMapper attendanceMapper,
                                   ConflictDetector conflictDetector) {
        this.registrationMapper = registrationMapper;
        this.activityMapper = activityMapper;
        this.organizations = organizations;
        this.studentMapper = studentMapper;
        this.attendanceMapper = attendanceMapper;
        this.conflictDetector = conflictDetector;
    }

    @Override
    @Transactional
    public void register(Long activityId) {
        // 1. 先以 FOR UPDATE 锁定活动父行（当前读），串行化本活动报名，锁持有到事务结束。
        //    必须放在任何一致性读之前：否则首个一致性读会提前建立 REPEATABLE READ 快照，
        //    后续 countValidRegistration 将读到过期人数快照，导致并发超额。
        Activity activity = requireActivityExistsForUpdate(activityId);
        if (activity.isForceParticipation()) throw new BusinessException("强制参与活动由系统自动报名");
        // 2. 学生身份（JWT → student）。先锁定学生行，再读取任何一致快照：
        //    同一学生并发报名两个不同活动时，后到事务必须看到前一个事务已提交的报名，
        //    否则两个活动会同时通过「已报名活动冲突」检查后都落库。
        Long studentId = lockCurrentStudentId();
        StudentVO student = getCurrentStudent();
        // 3. 活动状态（仅已发布/进行中可报名）；同时按时间兜底，避免定时任务延迟时
        //    已过结束时间的活动仍可报名/确认。
        checkActivityStatus(activity);
        if (hasEnded(activity)) {
            throw new BusinessException("活动已结束，无法报名");
        }
        // 4. 报名时间窗
        checkSignupTime(activity);
        // 5. 重复报名（status=1 已报名；status=2 待确认，必须先确认或取消）
        Registration existing = registrationMapper.selectByActivityAndStudent(activityId, studentId);
        if (existing != null && existing.getStatus() == STATUS_REGISTERED) {
            throw new BusinessException("您已经报名该活动");
        }
        if (existing != null && existing.getStatus() == STATUS_PENDING_CONFIRM) {
            throw new BusinessException("该活动已延期，请先确认是否继续参加");
        }
        // 6. 资格校验（专业/年级/班级/技能）
        checkQualifications(activityId, student, studentId);
        // 7. 人数上限（只统计 status=1；待确认/已取消不占名额）
        checkCapacity(activity);
        // 8. 课程时间冲突
        if (!activity.isForceParticipation()) checkCourseConflict(studentId, activity);
        // 9. 已报名活动时间冲突
        checkRegisteredActivityConflict(studentId, activity);
        // 10. 落库：无记录插入 / 已取消恢复（不重新 INSERT，保留历史）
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
    public void confirm(Long activityId) {
        // 与报名相同的行锁：确认也需要重新检查人数，必须串行化
        Activity activity = requireActivityExistsForUpdate(activityId);
        Long studentId = lockCurrentStudentId();
        StudentVO student = getCurrentStudent();
        requireConfirmableActivity(activity);

        Registration existing = registrationMapper.selectByActivityAndStudent(activityId, studentId);
        if (existing == null) {
            throw new BusinessException("您未报名该活动");
        }
        performConfirm(activity, student, existing, false);
    }

    /** 活动状态：确认不得绕过活动状态检查或结束时间边界 */
    private void requireConfirmableActivity(Activity activity) {
        if (activity.getStatus() != null && activity.getStatus() == ActivityStatus.CANCELLED) {
            throw new BusinessException("活动已取消，无法确认报名");
        }
        if (activity.getStatus() != null && activity.getStatus() == ActivityStatus.ARCHIVED) {
            throw new BusinessException("活动已归档，无法确认报名");
        }
        if (hasEnded(activity)) {
            throw new BusinessException("活动已结束，无法确认参加");
        }
        checkActivityStatus(activity);
    }

    /**
     * 学生确认与管理员代确认共用的业务校验与状态更新。
     * 必须传入报名所属学生，不能使用操作管理员身份代替。
     */
    private void performConfirm(Activity activity, StudentVO student, Registration existing,
                                boolean conditionalUpdate) {
        if (existing.getStatus() == null || existing.getStatus() == STATUS_CANCELLED) {
            throw new BusinessException("报名已取消，无法确认参加");
        }
        if (existing.getStatus() == STATUS_REGISTERED) {
            throw new BusinessException("该报名无需确认");
        }
        if (existing.getStatus() != STATUS_PENDING_CONFIRM) {
            throw new BusinessException("仅待确认报名可确认");
        }
        Long studentId = student.getId();
        // 复核资格（报名条件可能在延期/关键信息变更后收紧）
        checkQualifications(activity.getId(), student, studentId);
        // 复核人数上限（待确认不占名额，确认时重新占用）
        checkCapacity(activity);
        // 复核时间冲突（防止确认后产生冲突报名）
        if (!activity.isForceParticipation()) checkCourseConflict(studentId, activity);
        checkRegisteredActivityConflict(studentId, activity);

        // 在原报名行上恢复为有效报名，不新增记录；管理端使用条件更新防止并发状态漂移
        if (conditionalUpdate) {
            int affected = registrationMapper.confirmPendingById(existing.getId());
            if (affected != 1) {
                throw new BusinessException("报名状态已变化，请刷新后重试");
            }
        } else {
            registrationMapper.confirm(existing.getId());
        }
    }

    @Override
    @Transactional
    public void confirmByManager(Long activityId, Long registrationId) {
        Activity activity = requireActivityExistsForUpdate(activityId);
        requireManagerPermission(activity);
        requireConfirmableActivity(activity);

        Registration registration = registrationMapper.selectById(registrationId);
        if (registration == null) {
            throw new BusinessException("报名记录不存在");
        }
        if (!Objects.equals(registration.getActivityId(), activityId)) {
            throw new BusinessException("报名记录不属于该活动");
        }
        if (registration.getStatus() == null || registration.getStatus() != STATUS_PENDING_CONFIRM) {
            if (Objects.equals(registration.getStatus(), STATUS_REGISTERED)) {
                throw new BusinessException("该报名已确认，无需重复操作");
            }
            throw new BusinessException("仅待确认报名可代确认");
        }
        // 与学生自助确认保持相同锁顺序：活动行 → 学生行
        Long lockedStudentId = studentMapper.selectIdByIdForUpdate(registration.getStudentId());
        if (lockedStudentId == null) {
            throw new BusinessException("学生信息不存在");
        }
        StudentVO student = studentMapper.selectStudentById(registration.getStudentId());
        if (student == null) {
            throw new BusinessException("学生信息不存在");
        }
        performConfirm(activity, student, registration, true);

        ActivityChangeLog log = new ActivityChangeLog();
        log.setActivityId(activityId);
        log.setBatchNo("RC" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        log.setChangeType("REGISTRATION_CONFIRM");
        log.setFieldName("registration_status");
        log.setOldValue("registrationId=" + registrationId + ",status=2");
        log.setNewValue("status=1");
        log.setReason("管理员/负责人代确认待确认报名");
        log.setOperatorId(SecurityUtils.getUserId());
        activityMapper.insertChangeLog(log);
    }

    @Override
    @Transactional
    public void cancelPendingByManager(Long activityId, Long registrationId, String reason) {
        String normalizedReason = normalizeCancelReason(reason);
        Activity activity = requireActivityExistsForUpdate(activityId);
        requireManagerPermission(activity);
        // 活动结束仍允许清理待确认；已取消/已归档禁止
        if (activity.getStatus() == ActivityStatus.CANCELLED) {
            throw new BusinessException("活动已取消，无法代取消待确认报名");
        }
        if (activity.getStatus() == ActivityStatus.ARCHIVED) {
            throw new BusinessException("活动已归档，无法代取消待确认报名");
        }

        Registration registration = registrationMapper.selectById(registrationId);
        if (registration == null) {
            throw new BusinessException("报名记录不存在");
        }
        if (!Objects.equals(registration.getActivityId(), activityId)) {
            throw new BusinessException("报名记录不属于该活动");
        }
        if (registration.getStatus() == null || registration.getStatus() != STATUS_PENDING_CONFIRM) {
            if (Objects.equals(registration.getStatus(), STATUS_REGISTERED)) {
                throw new BusinessException("该报名不是待确认状态，请使用有效报名代取消");
            }
            throw new BusinessException("该报名已取消，无需重复操作");
        }

        int affected = registrationMapper.cancelPendingById(registrationId, normalizedReason);
        if (affected != 1) {
            throw new BusinessException("报名状态已变化，请刷新后重试");
        }

        ActivityChangeLog log = new ActivityChangeLog();
        log.setActivityId(activityId);
        log.setBatchNo("RC" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        log.setChangeType("REGISTRATION_PENDING_CANCEL");
        log.setFieldName("registration_status");
        log.setOldValue("registrationId=" + registrationId + ",status=2");
        log.setNewValue("status=0");
        log.setReason(normalizedReason);
        log.setOperatorId(SecurityUtils.getUserId());
        activityMapper.insertChangeLog(log);
    }

    @Override
    @Transactional
    public void cancel(Long activityId) {
        // 与报名/确认相同：锁定活动行与学生行，避免取消与确认并发时互相覆盖状态
        Activity activity = requireActivityExistsForUpdate(activityId);
        if (activity.isForceParticipation()) throw new BusinessException("强制参与活动请联系活动负责人代取消");
        Long studentId = lockCurrentStudentId();
        if (activity.getStatus() == ActivityStatus.CANCELLED) {
            throw new BusinessException("活动已取消，无法取消报名");
        }
        if (activity.getStatus() == ActivityStatus.ARCHIVED) {
            throw new BusinessException("活动已归档，无法取消报名");
        }

        Registration existing = registrationMapper.selectByActivityAndStudent(activityId, studentId);
        if (existing == null) {
            throw new BusinessException("您尚未报名该活动");
        }
        if (existing.getStatus() == STATUS_CANCELLED) {
            throw new BusinessException("您已经取消报名");
        }
        // 已签到的报名是实际参与记录，直接取消会造成签到统计与有效报名口径不一致；
        // 必须先由负责人撤销签到（保留撤销日志），学生才能取消报名。
        if (attendanceMapper.selectByRegistrationId(existing.getId()) != null) {
            throw new BusinessException("您已签到，无法取消报名；如需取消，请联系活动负责人撤销签到");
        }
        // D3：活动结束后不得撤销有效报名；待确认报名仍允许学生主动取消（清理入口）。
        // 同时按 end_time 判断，避免定时任务延迟把已结束活动仍当作进行中。
        if (existing.getStatus() == STATUS_REGISTERED && hasEnded(activity)) {
            throw new BusinessException("活动已结束，报名记录不可撤销");
        }
        String reason = existing.getStatus() == STATUS_PENDING_CONFIRM
                ? "学生取消延期后待确认报名" : "学生主动取消报名";
        registrationMapper.cancel(existing.getId(), reason);
    }

    @Override
    @Transactional
    public void cancelByManager(Long activityId, Long registrationId, String reason) {
        String normalizedReason = normalizeCancelReason(reason);
        // 先锁活动行，再读取报名/签到，保证与报名、取消、签到、延期、归档串行
        Activity activity = requireActivityExistsForUpdate(activityId);
        requireManagerPermission(activity);
        if (activity.getStatus() == ActivityStatus.CANCELLED) {
            throw new BusinessException("活动已取消，无法代取消报名");
        }
        if (activity.getStatus() == ActivityStatus.ARCHIVED) {
            throw new BusinessException("活动已归档，无法代取消报名");
        }
        if (hasEnded(activity)) {
            throw new BusinessException("活动已结束，无法代取消报名");
        }

        Registration registration = registrationMapper.selectById(registrationId);
        if (registration == null) {
            throw new BusinessException("报名记录不存在");
        }
        if (!Objects.equals(registration.getActivityId(), activityId)) {
            throw new BusinessException("报名记录不属于该活动");
        }
        if (registration.getStatus() == null || registration.getStatus() != STATUS_REGISTERED) {
            if (Objects.equals(registration.getStatus(), STATUS_PENDING_CONFIRM)) {
                throw new BusinessException("待确认报名暂不支持代取消");
            }
            throw new BusinessException("仅有效报名可代取消");
        }
        if (attendanceMapper.selectByRegistrationId(registrationId) != null) {
            throw new BusinessException("该学生已签到，请先撤销签到");
        }

        int affected = registrationMapper.cancelValidById(registrationId, normalizedReason);
        if (affected != 1) {
            throw new BusinessException("报名状态已变化，请刷新后重试");
        }

        ActivityChangeLog log = new ActivityChangeLog();
        log.setActivityId(activityId);
        log.setBatchNo("RC" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        log.setChangeType("REGISTRATION_CANCEL");
        log.setFieldName("registration_status");
        log.setOldValue("registrationId=" + registrationId + ",status=1");
        log.setNewValue("status=0");
        log.setReason(normalizedReason);
        log.setOperatorId(SecurityUtils.getUserId());
        activityMapper.insertChangeLog(log);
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
        vo.setCancelReason(existing.getCancelReason());
        vo.setConfirmTime(existing.getConfirmTime());
        return vo;
    }

    @Override
    public ConflictCheckVO checkConflict(Long activityId) {
        Activity activity = requireActivityExists(activityId);
        StudentVO student = getCurrentStudent();
        Long studentId = student.getId();

        ConflictCheckVO vo = new ConflictCheckVO();
        vo.setHasSchedule(conflictDetector.hasSchedule(studentId));
        vo.setConflicts(findTimeConflicts(activity, studentId));
        return vo;
    }

    // ---------- 可复用公共能力 ----------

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
    public List<String> findQualificationFailures(Long activityId, StudentVO student) {
        return qualificationFailures(activityId, student, student.getId());
    }

    @Override
    public List<ConflictVO> findTimeConflicts(Activity activity, Long studentId) {
        return activity.isForceParticipation() ? conflictDetector.registeredActivityConflicts(activity, studentId) : conflictDetector.allConflicts(activity, studentId);
    }

    @Override
    public PageResult<RegistrationVO> page(RegistrationQuery query) {
        requireManageable(query.getActivityId());
        normalizeAndValidateFilters(query);

        List<RegistrationVO> list = registrationMapper.selectRegistrationList(query);
        long total = registrationMapper.countRegistration(query);
        return PageResult.of(list, total);
    }

    @Override
    public RegistrationStatsVO stats(Long activityId) {
        requireManageable(activityId);
        return registrationMapper.countByStatus(activityId);
    }

    @Override
    public List<RegistrationVO> listForExport(RegistrationQuery query) {
        requireManageable(query.getActivityId());
        normalizeAndValidateFilters(query);
        List<RegistrationVO> result = new ArrayList<>();
        int offset = 0;
        while (true) {
            List<RegistrationVO> batch = registrationMapper.selectRegistrationListForExport(
                    query, offset, EXPORT_BATCH_SIZE);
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

    /** 查询条件与列表/导出一致：keyword 去空白；状态只允许既定取值 */
    private void normalizeAndValidateFilters(RegistrationQuery query) {
        if (query.getKeyword() != null) {
            String keyword = query.getKeyword().trim();
            query.setKeyword(keyword.isEmpty() ? null : keyword);
        }
        if (query.getStatus() != null && query.getStatus() != 0
                && query.getStatus() != STATUS_REGISTERED && query.getStatus() != STATUS_PENDING_CONFIRM) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "报名状态参数不合法，应为 0/1/2");
        }
        if (query.getAttendanceStatus() != null
                && query.getAttendanceStatus() != 0 && query.getAttendanceStatus() != 1) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "签到状态参数不合法，应为 0/1");
        }
    }

    /** 名单/统计权限：管理员不受限；负责人仅可操作自己创建的活动 */
    private void requireManageable(Long activityId) {
        Activity activity = requireActivityExists(activityId);
        if (!organizations.isOrganizationAdmin(activity)
                && !organizations.isAuthorizedOwner(activity)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动报名名单");
        }
    }

    // ---------- 报名资格校验 ----------

    /**
     * 活动是否已结束：状态已是已结束，或 end_time 已到/已过。
     *
     * <p>状态与时间同时判断，避免定时任务最长 60 秒延迟期间出现
     * 「活动已结束但仍可报名/确认/撤销有效报名」的窗口。</p>
     */
    private boolean hasEnded(Activity activity) {
        if (activity.getStatus() != null && activity.getStatus() == ActivityStatus.ENDED) {
            return true;
        }
        return activity.getEndTime() != null && !LocalDateTime.now().isBefore(activity.getEndTime());
    }

    /** 活动状态：仅已发布(2)/进行中(3)允许报名/确认；已归档明确拒绝 */
    private void checkActivityStatus(Activity activity) {
        int status = activity.getStatus();
        if (status == ActivityStatus.ARCHIVED) {
            throw new BusinessException("活动已归档，无法报名");
        }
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

    private List<String> signupTimeFailures(Activity activity) {
        List<String> failures = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);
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

    private void checkQualifications(Long activityId, StudentVO student, Long studentId) {
        List<String> failures = qualificationFailures(activityId, student, studentId);
        if (!failures.isEmpty()) {
            throw new BusinessException(failures.get(0));
        }
    }

    /**
     * 资格未满足的原因（按 专业 → 年级 → 班级 → 技能 顺序），满足则返回空集合。
     * 同维度内部 OR，技能 AND；未配置的维度表示不限制。
     */
    private List<String> qualificationFailures(Long activityId, StudentVO student, Long studentId) {
        List<String> failures = new ArrayList<>();
        var requirements = activityMapper.requirementsByType(activityId);
        List<Long> majorIds = requirements.getOrDefault("MAJOR", List.of());
        if (!majorIds.isEmpty() && !majorIds.contains(student.getMajorId())) {
            failures.add("你的专业不符合该活动报名要求");
        }
        List<Long> gradeIds = requirements.getOrDefault("GRADE", List.of());
        if (!gradeIds.isEmpty() && !gradeIds.contains(student.getGradeId())) {
            failures.add("你的年级不符合该活动报名要求");
        }
        List<Long> classIds = requirements.getOrDefault("CLASS", List.of());
        if (!classIds.isEmpty() && !classIds.contains(student.getClassId())) {
            failures.add("你的班级不符合该活动报名要求");
        }
        List<Long> skillIds = requirements.getOrDefault("SKILL", List.of());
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

    private void checkCourseConflict(Long studentId, Activity activity) {
        List<ConflictVO> conflicts = conflictDetector.courseConflicts(activity, studentId);
        if (!conflicts.isEmpty()) {
            throw new BusinessException(conflicts.get(0).getMessage());
        }
    }

    private void checkRegisteredActivityConflict(Long studentId, Activity activity) {
        List<ConflictVO> conflicts = conflictDetector.registeredActivityConflicts(activity, studentId);
        if (!conflicts.isEmpty()) {
            throw new BusinessException(conflicts.get(0).getMessage());
        }
    }

    // ---------- 内部工具 ----------

    /** 管理端报名操作权限：ADMIN 全院，ACTIVITY_OWNER 仅当前 creator_id 本人 */
    private void requireManagerPermission(Activity activity) {
        boolean admin = organizations.isOrganizationAdmin(activity);
        boolean currentOwner = organizations.isAuthorizedOwner(activity);
        if (!admin && !currentOwner) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权操作该活动报名");
        }
    }

    private String normalizeCancelReason(String reason) {
        String normalized = reason == null ? null : reason.trim();
        if (normalized == null || normalized.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "取消原因不能为空");
        }
        if (normalized.length() > 500) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "取消原因不能超过500字");
        }
        return normalized;
    }

    private Activity requireActivityExists(Long activityId) {
        Activity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        return activity;
    }

    private Activity requireActivityExistsForUpdate(Long activityId) {
        Activity activity = activityMapper.selectByIdForUpdate(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        return activity;
    }

    /**
     * 锁定当前登录学生行（当前读），必须在事务内调用。
     *
     * <p>只用 activity 行锁只能串行化「同一活动」的报名；同一学生同时报名两个不同活动时，
     * 两个事务会各自锁住自己的活动行，若没有学生行锁，双方的冲突检查都可能看不到对方
     * 尚未提交的报名，从而产生时间重叠的有效报名。锁定学生行后，两个事务按学生维度串行，
     * 后到者能在当前读之后看到先到者已提交的报名并判定冲突。</p>
     */
    private Long lockCurrentStudentId() {
        Long userId = SecurityUtils.getUserId();
        if (userId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "请先登录");
        }
        Long studentId = studentMapper.selectIdByUserIdForUpdate(userId);
        if (studentId == null) {
            throw new BusinessException("学生信息不存在");
        }
        return studentId;
    }
}
