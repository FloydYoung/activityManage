package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.constant.RegistrationStatus;
import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.dto.ActivityAuditDTO;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.dto.ActivityConditionDTO;
import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.dto.ActivityKeyChangeDTO;
import com.xingong.activitymanage.activity.dto.ActivityPostponeDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityAudit;
import com.xingong.activitymanage.activity.entity.ActivityChangeLog;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.entity.ActivityType;
import com.xingong.activitymanage.activity.mapper.ActivityTypeMapper;
import com.xingong.activitymanage.activity.mapper.AttendanceMapper;
import com.xingong.activitymanage.activity.mapper.RegistrationMapper;
import com.xingong.activitymanage.activity.service.ActivityPosterService;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.service.ConflictDetector;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.service.TagService;
import com.xingong.activitymanage.activity.vo.ActivityChangeVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionOptionVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionVO;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
import com.xingong.activitymanage.activity.vo.ActivityStatsVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.activity.vo.AffectedRegistrationVO;
import com.xingong.activitymanage.activity.vo.ConflictVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.notice.constant.NoticeType;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.system.mapper.GradeMapper;
import com.xingong.activitymanage.system.mapper.MajorMapper;
import com.xingong.activitymanage.system.mapper.StudentClassMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import com.xingong.activitymanage.activity.venue.VenueBookingService;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 活动服务实现（状态机、权限、业务校验集中于此）
 */
@Service
public class ActivityServiceImpl implements ActivityService {
    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.activity.application.ActivityUpdates updates;

    /** 导出批次大小：避免一次查询把全部活动载入内存 */
    private static final int EXPORT_BATCH_SIZE = 100;

    private static final String CHANGE_POSTPONE = "POSTPONE";
    private static final String CHANGE_KEY = "KEY_CHANGE";
    private static final String CHANGE_CANCEL = "CANCEL";
    private static final String CHANGE_ARCHIVE = "ARCHIVE";

    private static final DateTimeFormatter CHANGE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter BATCH_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final ActivityMapper activityMapper;
    private final ActivityOrganizationService organizations;
    private final VenueBookingService bookings;
    private final ActivityTypeMapper activityTypeMapper;
    private final MajorMapper majorMapper;
    private final GradeMapper gradeMapper;
    private final StudentClassMapper studentClassMapper;
    private final TagService tagService;
    private final RegistrationMapper registrationMapper;
    private final RegistrationService registrationService;
    private final AttendanceMapper attendanceMapper;
    private final ConflictDetector conflictDetector;
    private final NoticeService noticeService;
    private final ActivityPosterService activityPosterService;

    public ActivityServiceImpl(ActivityMapper activityMapper, ActivityTypeMapper activityTypeMapper,
                               MajorMapper majorMapper, GradeMapper gradeMapper,
                               StudentClassMapper studentClassMapper, TagService tagService,
                               RegistrationMapper registrationMapper,
                               RegistrationService registrationService,
                               AttendanceMapper attendanceMapper,
                               ConflictDetector conflictDetector,
                               NoticeService noticeService,
                               ActivityPosterService activityPosterService, ActivityOrganizationService organizations, VenueBookingService bookings) {
        this.bookings=bookings;
        this.activityMapper = activityMapper;
        this.organizations = organizations;
        this.activityTypeMapper = activityTypeMapper;
        this.majorMapper = majorMapper;
        this.gradeMapper = gradeMapper;
        this.studentClassMapper = studentClassMapper;
        this.tagService = tagService;
        this.registrationMapper = registrationMapper;
        this.registrationService = registrationService;
        this.attendanceMapper = attendanceMapper;
        this.conflictDetector = conflictDetector;
        this.noticeService = noticeService;
        this.activityPosterService = activityPosterService;
    }

    @Override
    @Transactional
    public Long create(ActivityCreateDTO dto) {
        return insertActivity(dto,false);
    }

    @Override
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Long createApproved(ActivityCreateDTO dto,Long applicationId,int revision) {
        if(dto.getStartTime()==null || dto.getSignupStartTime()==null || dto.getSignupEndTime()==null
                || !dto.getSignupEndTime().isAfter(LocalDateTime.now()))
            throw new BusinessException("报名时间缺失或已截止，请退回立项调整时间");
        Long id=insertActivity(dto,true);
        writeChange(id,newBatchNo(),"APPLICATION_GENERATED","application_id",null,applicationId,
                "立项版本 "+revision+" 审批完成，生成待发布活动");
        return id;
    }

    private Long insertActivity(ActivityCreateDTO dto,boolean approved) {
        requireEnabledType(dto.getTypeId());
        validateMaxParticipants(dto.getMaxParticipants());
        validateTimes(dto.getStartTime(), dto.getEndTime(), dto.getSignupStartTime(), dto.getSignupEndTime());
        List<Long> interestTagIds = normalizeInterestTagIds(dto.getInterestTagIds());
        if (interestTagIds == null) {
            interestTagIds = new ArrayList<>();
        }
        validateActivityInterestTags(interestTagIds, java.util.Collections.emptyList());

        Activity activity = new Activity();
        activity.setActivityName(dto.getActivityName());
        activity.setTypeId(dto.getTypeId());
        activity.setDescription(dto.getDescription());
        activity.setLocation(dto.getLocation());
        activity.setStartTime(dto.getStartTime());
        activity.setEndTime(dto.getEndTime());
        activity.setSignupStartTime(dto.getSignupStartTime());
        activity.setSignupEndTime(dto.getSignupEndTime());
        activity.setMaxParticipants(dto.getMaxParticipants());
        activity.setStatus(ActivityStatus.DRAFT);
        var plan = approved
                ? organizations.approvedPlan(dto.getHostOrganizationId(),dto.getUndertakingOrganizationIds(),dto.getOwnerId())
                : organizations.plan(dto.getHostOrganizationId(), dto.getUndertakingOrganizationIds(),
                dto.getOwnerId(), true);
        activity.setCreatorId(plan.owner());
        activity.setAttendanceMode(dto.getAttendanceMode());
        activity.setForceParticipation(dto.isForceParticipation());
        int inserted=activityMapper.insert(activity);
        if(approved && (inserted!=1 || activity.getId()==null)) throw new BusinessException("待发布活动生成失败");
        organizations.save(activity.getId(), plan);
        if (!interestTagIds.isEmpty()) {
            activityMapper.insertInterestTags(activity.getId(), interestTagIds);
        }
        // 海报在创建时一并绑定；校验失败会连同活动插入一起回滚
        if (dto.getPosterFileId() != null) {
            activityPosterService.attach(activity.getId(), dto.getPosterFileId());
        }
        return activity.getId();
    }

    @Override
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void update(Long id, ActivityUpdateDTO dto) {
        Activity activity = requireWritableForUpdate(id,true);
        int status = activity.getStatus();
        if(status==ActivityStatus.PUBLISHED || status==ActivityStatus.IN_PROGRESS)throw new BusinessException("请通过活动变更申请修改");
        organizations.replace(activity, dto.getHostOrganizationId(), dto.getUndertakingOrganizationIds());

        if (status == ActivityStatus.DRAFT) {
            if (isBlank(dto.getActivityName())) {
                throw new BusinessException("活动名称不能为空");
            }
            if (dto.getTypeId() == null) {
                throw new BusinessException("活动类型不能为空");
            }
            if (dto.getStartTime() == null) {
                throw new BusinessException("开始时间不能为空");
            }
            if (dto.getEndTime() == null) {
                throw new BusinessException("结束时间不能为空");
            }
            if (dto.getSignupEndTime() == null) {
                throw new BusinessException("报名截止时间不能为空");
            }
            if (dto.getMaxParticipants() == null) {
                throw new BusinessException("最大参与人数不能为空");
            }
            // 草稿编辑：保留原有类型（即使已停用）允许继续保存；切换类型时只能选启用类型
            if (Objects.equals(dto.getTypeId(), activity.getTypeId())) {
                requireTypeExists(dto.getTypeId());
            } else {
                requireEnabledType(dto.getTypeId());
            }
            validateMaxParticipants(dto.getMaxParticipants());
            validateTimes(dto.getStartTime(), dto.getEndTime(), dto.getSignupStartTime(), dto.getSignupEndTime());

            Activity update = new Activity();
            update.setId(id);
            update.setActivityName(dto.getActivityName());
            update.setTypeId(dto.getTypeId());
            update.setDescription(dto.getDescription());
            update.setLocation(dto.getLocation());
            update.setStartTime(dto.getStartTime());
            update.setEndTime(dto.getEndTime());
            update.setSignupStartTime(dto.getSignupStartTime());
            update.setSignupEndTime(dto.getSignupEndTime());
            update.setMaxParticipants(dto.getMaxParticipants());
            bookings.sync(activity,update.getStartTime(),update.getEndTime(),update.getMaxParticipants(),update.getLocation(),"活动草稿调整");
            activityMapper.update(update);
            replaceInterestTags(id, dto.getInterestTagIds());
        } else if (status == ActivityStatus.ARCHIVED) {
            throw new BusinessException("活动已归档，不可编辑");
        } else {
            throw new BusinessException("当前状态不可编辑");
        }
    }

    @Override
    @Transactional
    public void updateInterestTags(Long id, List<Long> interestTagIds) {
        // 锁定活动行并校验 ADMIN/负责人归属；不校验状态，补全标签不改变活动状态
        requireWritableForUpdate(id);
        List<Long> ids = normalizeInterestTagIds(interestTagIds);
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请至少选择一个兴趣标签");
        }
        // 补全入口要求全部为公共有效兴趣标签；不允许沿用已停用标签绕过校验
        validateRefs("活动兴趣标签", ids, activityMapper.countInterestTags(ids));
        if (activityMapper.countPublicInterestTags(ids) != ids.size()) {
            throw new BusinessException("存在未审核、驳回或已停用的兴趣标签，不能保存");
        }
        activityMapper.deleteInterestTags(id);
        activityMapper.insertInterestTags(id, ids);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Activity activity = requireWritableForUpdate(id);
        if (activity.getStatus() != ActivityStatus.DRAFT) {
            throw new BusinessException("仅草稿状态的活动可删除");
        }
        clearRequirements(id);
        activityMapper.deleteInterestTags(id);
        activityMapper.deleteAuditsByActivityId(id);
        activityMapper.deleteChangeLogsByActivityId(id);
        organizations.remove(id);
        activityMapper.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<ActivityVO> page(ActivityQuery query) {
        organizations.applyScope(query);
        List<ActivityVO> list = activityMapper.selectActivityList(query);
        organizations.fillPage(list);
        var user = SecurityUtils.getLoginUser();
        if (user != null && "OWNER".equals(user.activeWorkspace) && SecurityUtils.hasRole("ACTIVITY_OWNER")) {
            var ended = list.stream().filter(v -> v.getStatus() == ActivityStatus.ENDED
                    && Boolean.TRUE.equals(v.getManagementAllowed())
                    && Objects.equals(v.getCreatorId(), SecurityUtils.getUserId()))
                    .collect(Collectors.toMap(ActivityVO::getId, v -> v));
            if (!ended.isEmpty()) {
                for (var stage : activityMapper.ownerStages(new ArrayList<>(ended.keySet())))
                    ended.get(stage.getId()).setOwnerStage(stage.getOwnerStage());
            }
        }
        fillParticipation(list);
        long total = activityMapper.countActivity(query);
        return PageResult.of(list, total);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActivityVO> listForExport(ActivityQuery query) {
        organizations.applyScope(query);
        List<ActivityVO> result = new ArrayList<>();
        int pageNum = 1;
        while (true) {
            query.setPageNum(pageNum);
            query.setPageSize(EXPORT_BATCH_SIZE);
            List<ActivityVO> batch = activityMapper.selectActivityListForExport(query);
            if (batch.isEmpty()) {
                break;
            }
            organizations.fillPage(batch);
            result.addAll(batch);
            if (batch.size() < EXPORT_BATCH_SIZE) {
                break;
            }
            pageNum++;
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public ActivityDetailVO getDetail(Long id) {
        ActivityVO vo = activityMapper.selectActivityVOById(id);
        if (vo == null) {
            throw new BusinessException("活动不存在");
        }
        organizations.read(vo);
        ActivityDetailVO detail = new ActivityDetailVO();
        BeanUtils.copyProperties(vo, detail);
        fillParticipation(List.of(detail));
        detail.participation=activityMapper.participation(id);
        detail.setConditions(buildConditions(id));
        detail.setInterestTags(activityMapper.selectInterestTags(id));
        detail.setAudits(activityMapper.selectAuditsByActivityId(id));
        // 变更历史属于管理信息，仅管理员/负责人可见
        if (Boolean.TRUE.equals(vo.getManagementAllowed())) {
            detail.setChangeLogs(activityMapper.selectChangeLogsByActivityId(id));
            if(vo.getStatus()==ActivityStatus.ENDED || vo.getStatus()==ActivityStatus.ARCHIVED)
                detail.executionStage=vo.getStatus()==ActivityStatus.ARCHIVED?"ARCHIVED":
                        java.util.Objects.requireNonNullElse(activityMapper.executionStage(id),"OPEN");
        }
        return detail;
    }

    @Override
    @Transactional(readOnly = true)
    public ActivityConditionVO getConditions(Long id) {
        ActivityVO vo = activityMapper.selectActivityVOById(id);
        if (vo == null) {
            throw new BusinessException("活动不存在");
        }
        organizations.read(vo);
        return buildConditions(id);
    }

    @Override
    public ActivityConditionOptionVO getConditionOptions() {
        ActivityConditionOptionVO vo = new ActivityConditionOptionVO();
        vo.setMajors(majorMapper.selectMajorList());
        vo.setGrades(gradeMapper.selectGradeList(null));
        vo.setClasses(studentClassMapper.selectClassList(null));
        vo.setSkillTags(tagService.list(TagType.SKILL));
        return vo;
    }

    @Override
    @Transactional
    public void saveConditions(Long id, ActivityConditionDTO dto) {
        Activity activity = requireWritableForUpdate(id);
        if (activity.getStatus() != ActivityStatus.DRAFT) {
            throw new BusinessException("仅草稿状态可编辑报名条件");
        }

        List<Long> majorIds = normalize(dto.getMajorIds());
        List<Long> gradeIds = normalize(dto.getGradeIds());
        List<Long> classIds = normalize(dto.getClassIds());
        List<Long> skillIds = normalize(dto.getSkillIds());
        // 已关联的停用技能标签允许保留；新增标签必须是启用状态
        List<Long> currentSkillIds = activityMapper.selectSkillConditionIds(id);
        List<Long> currentSkillSet = currentSkillIds == null ? java.util.Collections.emptyList() : currentSkillIds;

        if (majorIds != null) {
            validateRefs("专业", majorIds, activityMapper.countMajors(majorIds));
        }
        if (gradeIds != null) {
            validateRefs("年级", gradeIds, activityMapper.countGrades(gradeIds));
        }
        if (classIds != null) {
            validateRefs("班级", classIds, activityMapper.countClasses(classIds));
        }
        if (skillIds != null) {
            validateRefs("技能标签", skillIds, activityMapper.countSkillTags(skillIds));
            List<Long> addedSkillIds = skillIds.stream()
                    .filter(item -> !currentSkillSet.contains(item))
                    .collect(Collectors.toList());
            if (!addedSkillIds.isEmpty()
                    && activityMapper.countEnabledSkillTags(addedSkillIds) != addedSkillIds.size()) {
                throw new BusinessException("存在已停用的技能标签，不能新增选择");
            }
        }

        clearRequirements(id);

        if (majorIds != null) {
            activityMapper.insertMajorConditions(id, majorIds);
        }
        if (gradeIds != null) {
            activityMapper.insertGradeConditions(id, gradeIds);
        }
        if (classIds != null) {
            activityMapper.insertClassConditions(id, classIds);
        }
        if (skillIds != null) {
            activityMapper.insertSkillConditions(id, skillIds);
        }
    }

    @Override
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void submit(Long id) {
        Activity activity = requireWritableForUpdate(id);
        if (activity.getStatus() != ActivityStatus.DRAFT) {
            throw new BusinessException("仅草稿状态的活动可提交审核");
        }
        bookings.sync(activity,activity.getStartTime(),activity.getEndTime(),activity.getMaxParticipants(),activity.getLocation(),"提交审核");
        activityMapper.updateStatus(id, ActivityStatus.PENDING);
    }

    @Override
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void publish(Long id) {
        Activity activity=activityMapper.selectByIdForUpdate(id);
        if(activity==null || !organizations.isAuthorizedOwner(activity))
            throw new BusinessException(403,"仅当前活动的授权负责人可确认发布");
        if(activity.getStatus()!=ActivityStatus.DRAFT || !activityMapper.approvedSource(id))
            throw new BusinessException("活动已发布或未通过立项审批，请刷新后重试");
        if(isBlank(activity.getActivityName()) || isBlank(activity.getDescription()) || isBlank(activity.getLocation())
                || activity.getStartTime()==null || activity.getEndTime()==null || activity.getSignupStartTime()==null
                || activity.getSignupEndTime()==null || activity.getMaxParticipants()==null)
            throw new BusinessException("活动基本信息、容量或报名时间不完整");
        requireEnabledType(activity.getTypeId());
        validateMaxParticipants(activity.getMaxParticipants());
        validateTimes(activity.getStartTime(),activity.getEndTime(),activity.getSignupStartTime(),activity.getSignupEndTime());
        if(!activity.getSignupEndTime().isAfter(LocalDateTime.now()))
            throw new BusinessException("报名时间已截止，无法发布");
        bookings.sync(activity,activity.getStartTime(),activity.getEndTime(),activity.getMaxParticipants(),activity.getLocation(),"立项确认发布");
        publishApproved(activity);
        writeChange(id,newBatchNo(),"PUBLISH","status",ActivityStatus.DRAFT,ActivityStatus.PUBLISHED,"负责人确认发布");
        noticeService.sendAfterCommit(activity.getCreatorId(), NoticeType.ACTIVITY_APPROVED,
                "活动已发布","您负责的活动《"+activity.getActivityName()+"》已确认发布。","ACTIVITY",id);
    }

    private void publishApproved(Activity activity) {
        if(activity.isForceParticipation()) registrationService.enrollOnPublication(activity);
        if(activityMapper.updateStatus(activity.getId(),ActivityStatus.PUBLISHED)!=1)
            throw new BusinessException("发布状态更新失败，操作已回滚");
    }

    @Override
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void audit(Long id, ActivityAuditDTO dto) {
        // FOR UPDATE 串行化审核：多个管理员同时审核同一活动时，后到者会读到已变更状态并拒绝
        Activity activity = activityMapper.selectByIdForUpdate(id);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        if (!organizations.isOrganizationAdmin(activity)) throw new BusinessException(403, "无权审核该主办组织的活动");
        if (java.util.Objects.equals(activity.getCreatorId(),SecurityUtils.getUserId()))
            throw new BusinessException(403, "不能审核本人负责的活动");
        if (activity.getStatus() != ActivityStatus.PENDING) {
            throw new BusinessException("仅待审核状态的活动可审核");
        }
        boolean approved = Boolean.TRUE.equals(dto.getApproved());
        if (!approved && isBlank(dto.getRemark())) {
            throw new BusinessException("驳回原因不能为空");
        }

        if(approved) bookings.sync(activity,activity.getStartTime(),activity.getEndTime(),activity.getMaxParticipants(),activity.getLocation(),"活动审核");
        if (approved) publishApproved(activity);
        else if (activityMapper.updateStatus(id, ActivityStatus.DRAFT)!=1) throw new BusinessException("审核状态更新失败，发布已回滚");

        ActivityAudit audit = new ActivityAudit();
        audit.setActivityId(id);
        audit.setAuditorId(SecurityUtils.getUserId());
        audit.setAuditResult(approved ? ActivityStatus.AUDIT_APPROVED : ActivityStatus.AUDIT_REJECTED);
        audit.setRejectReason(approved ? null : dto.getRemark());
        activityMapper.insertAudit(audit);

        if (approved) {
            noticeService.sendAfterCommit(activity.getCreatorId(), NoticeType.ACTIVITY_APPROVED,
                    "活动审核通过",
                    "您提交的活动《" + activity.getActivityName() + "》已审核通过并发布。",
                    "ACTIVITY", id);
        } else {
            noticeService.sendAfterCommit(activity.getCreatorId(), NoticeType.ACTIVITY_REJECTED,
                    "活动审核驳回",
                    "您提交的活动《" + activity.getActivityName() + "》被驳回，原因："
                            + dto.getRemark() + "。请修改后重新提交审核。",
                    "ACTIVITY", id);
        }
    }

    @Override
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void cancel(Long id, ActivityCancelDTO dto) {
        Activity activity = requireWritableForUpdate(id);
        int status = activity.getStatus();
        if (status != ActivityStatus.PUBLISHED && status != ActivityStatus.IN_PROGRESS) {
            throw new BusinessException("仅已发布或进行中的活动可取消");
        }
        // activity.cancel_reason 允许 NULL，业务层强制要求原因
        if (isBlank(dto.getCancelReason())) {
            throw new BusinessException("取消原因不能为空");
        }

        // 变更前先取两类报名：有效报名保持不变；待确认报名随活动取消自动取消。
        List<AffectedRegistrationVO> pending =
                registrationMapper.selectAffectedRegistrations(id, RegistrationStatus.PENDING_CONFIRM);

        String batchNo = newBatchNo();
        bookings.cancelActivity(id,dto.getCancelReason());
        updates.cancelled(activity,batchNo,dto.getCancelReason(),dto.isRequireAck());
        activityMapper.updateCancel(id, ActivityStatus.CANCELLED, dto.getCancelReason());
        writeChange(id, batchNo, CHANGE_CANCEL, "status", status, ActivityStatus.CANCELLED,
                dto.getCancelReason());

        if (!pending.isEmpty()) {
            // registration.cancel_reason 为 VARCHAR(200)，activity.cancel_reason 最长 200，
            // 拼接前缀后必须截断，避免数据库写入失败导致整个取消事务回滚。
            String pendingReason = truncate("活动已取消：" + dto.getCancelReason(), 200);
            registrationMapper.autoCancelPendingByActivity(id, pendingReason);
            writeChange(id, batchNo, CHANGE_CANCEL, "pending_registration_status",
                    pending.size(), 0, dto.getCancelReason());
        }

    }

    @Override
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void postpone(Long id, ActivityPostponeDTO dto) {
        
        Activity activity = requireWritableForUpdate(id);
        if (activity.getStatus() != ActivityStatus.PUBLISHED
                && activity.getStatus() != ActivityStatus.IN_PROGRESS) {
            throw new BusinessException("仅已发布或进行中的活动可延期");
        }
        LocalDateTime oldStart = activity.getStartTime();
        LocalDateTime oldEnd = activity.getEndTime();
        LocalDateTime oldSignupStart = activity.getSignupStartTime();
        LocalDateTime oldSignupEnd = activity.getSignupEndTime();

        LocalDateTime newStart = dto.getStartTime();
        LocalDateTime newEnd = dto.getEndTime();
        LocalDateTime newSignupStart = dto.getSignupStartTime() != null
                ? dto.getSignupStartTime() : oldSignupStart;
        LocalDateTime newSignupEnd = dto.getSignupEndTime() != null
                ? dto.getSignupEndTime() : oldSignupEnd;
        validateTimes(newStart, newEnd, newSignupStart, newSignupEnd);
        bookings.sync(activity,newStart,newEnd,activity.getMaxParticipants(),activity.getLocation(),"活动延期");
        // D4：进行中活动开始时间不可修改，只允许延长结束时间。
        validateInProgressTimeChange(activity, newStart, newEnd, newSignupStart, newSignupEnd);

        if (Objects.equals(oldStart, newStart) && Objects.equals(oldEnd, newEnd)
                && Objects.equals(oldSignupStart, newSignupStart)
                && Objects.equals(oldSignupEnd, newSignupEnd)) {
            throw new BusinessException("延期后的时间与当前时间一致");
        }

        // 延期与「关键信息变更中的时间调整」共用同一套报名复核逻辑，
        // 不允许一条接口自动取消/转待确认、另一条接口直接改时间。
        TimeChangeResult result = applyTimeChange(activity, newStart, newEnd, newSignupStart,
                newSignupEnd, dto.getReason(), CHANGE_POSTPONE, "活动延期", "已延期至", newBatchNo());
        sendPostponeNotices(activity, result, dto.getReason());
    }

    /**
     * 统一的时间调整落库与报名复核：
     * 1) 写入字段级变更历史并更新活动时间；
     * 2) 仅当活动起止时间真正变化时，重新校验当前 status=1 的报名：
     *    有课程/已报名活动冲突 → 自动取消（保留原行与原因）；无冲突 → 转待确认。
     *    通知不在本方法内发送，由调用方在本次操作全部变更确定后按 userId 合并发送。
     *
     * <p>调用方必须已持有活动行锁；待确认/已取消报名不重复处理，保证重复延期幂等。</p>
     *
     * @return 时间调整结果：自动取消的报名 ID，以及每名受影响学生唯一的通知结果。
     *         调用方负责在本次业务操作的全部变更确定后统一发送通知，避免同一学生收到多条。
     */
    private TimeChangeResult applyTimeChange(Activity activity, LocalDateTime newStart, LocalDateTime newEnd,
                                             LocalDateTime newSignupStart, LocalDateTime newSignupEnd,
                                             String reason, String changeType, String operationLabel,
                                             String timeChangeVerb, String batchNo) {
        Long id = activity.getId();
        writeIfChanged(id, batchNo, changeType, "start_time",
                activity.getStartTime(), newStart, reason);
        writeIfChanged(id, batchNo, changeType, "end_time",
                activity.getEndTime(), newEnd, reason);
        writeIfChanged(id, batchNo, changeType, "signup_start_time",
                activity.getSignupStartTime(), newSignupStart, reason);
        writeIfChanged(id, batchNo, changeType, "signup_end_time",
                activity.getSignupEndTime(), newSignupEnd, reason);

        activityMapper.updateTimes(id, newStart, newEnd, newSignupStart, newSignupEnd);

        boolean activityTimeChanged = !Objects.equals(activity.getStartTime(), newStart)
                || !Objects.equals(activity.getEndTime(), newEnd);
        if (!activityTimeChanged) {
            // 仅调整报名时间窗不影响已报名学生的活动时间冲突
            return TimeChangeResult.unchanged();
        }

        // 只处理当前有效报名；待确认/已取消不重复翻转（重复延期不会重复通知）
        Activity newActivity = copyWithTimes(activity, newStart, newEnd);
        List<AffectedRegistrationVO> valid =
                registrationMapper.selectAffectedRegistrations(id, RegistrationStatus.REGISTERED);
        String period = CHANGE_TIME_FORMAT.format(newStart) + " ~ " + CHANGE_TIME_FORMAT.format(newEnd);
        Set<Long> autoCancelledIds = new HashSet<>();
        List<TimeChangeOutcome> outcomes = new ArrayList<>();

        for (AffectedRegistrationVO reg : valid) {
            // 已签到是实际参与记录，不能因时间调整被回退为待确认或自动取消；
            // 进行中活动延长结束时间时尤其常见，签到撤销必须继续走负责人的显式撤销流程。
            if (attendanceMapper.selectByRegistrationId(reg.getRegistrationId()) != null) {
                continue;
            }
            List<ConflictVO> conflicts = newActivity.isForceParticipation()
                    ? conflictDetector.registeredActivityConflicts(newActivity, reg.getStudentId())
                    : conflictDetector.allConflicts(newActivity, reg.getStudentId());
            if (!conflicts.isEmpty()) {
                String target = conflictTarget(conflicts.get(0));
                String cancelReason = truncate(operationLabel + "后与" + target + "冲突，系统自动取消报名", 200);
                registrationMapper.autoCancel(reg.getRegistrationId(), cancelReason);
                autoCancelledIds.add(reg.getRegistrationId());
                outcomes.add(new TimeChangeOutcome(reg.getUserId(), true, target));
            } else {
                registrationMapper.markPendingConfirm(reg.getRegistrationId());
                outcomes.add(new TimeChangeOutcome(reg.getUserId(), false, null));
            }
        }
        return new TimeChangeResult(autoCancelledIds, outcomes, period, operationLabel, timeChangeVerb);
    }

    @Override
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void changeKeyInfo(Long id, ActivityKeyChangeDTO dto) {
        
        Activity activity = requireWritableForUpdate(id);
        if (activity.getStatus() != ActivityStatus.PUBLISHED
                && activity.getStatus() != ActivityStatus.IN_PROGRESS) {
            throw new BusinessException("仅已发布或进行中的活动可变关键信息");
        }
        if (isBlank(dto.getReason())) {
            throw new BusinessException("变更原因不能为空");
        }

        String reason = dto.getReason();
        String batchNo = newBatchNo();
        boolean changed = false;

        // ---------- 地点 ----------
        String newLocation = dto.getLocation();
        if (newLocation != null && !Objects.equals(newLocation, activity.getLocation())) {
            if (isBlank(newLocation)) {
                throw new BusinessException("活动地点不能为空");
            }
            activityMapper.updateLocation(id, newLocation);
            writeChange(id, batchNo, CHANGE_KEY, "location", activity.getLocation(), newLocation, reason);
            changed = true;
        }

        // ---------- 时间（活动 + 报名） ----------
        // 时间调整会把 status=1 的报名转为待确认或自动取消，因此先保存变更前的有效报名，
        // 供后面的条件收紧校验使用；否则校验时已查不到这些记录，条件收紧会被静默跳过。
        List<AffectedRegistrationVO> validBeforeChange =
                registrationMapper.selectAffectedRegistrations(id, RegistrationStatus.REGISTERED);
        Set<Long> autoCancelledIds = new HashSet<>();
        TimeChangeResult timeResult = null;

        LocalDateTime newStart = dto.getStartTime() != null ? dto.getStartTime() : activity.getStartTime();
        LocalDateTime newEnd = dto.getEndTime() != null ? dto.getEndTime() : activity.getEndTime();
        LocalDateTime newSignupStart = dto.getSignupStartTime() != null
                ? dto.getSignupStartTime() : activity.getSignupStartTime();
        LocalDateTime newSignupEnd = dto.getSignupEndTime() != null
                ? dto.getSignupEndTime() : activity.getSignupEndTime();
        boolean timeChanged = !Objects.equals(newStart, activity.getStartTime())
                || !Objects.equals(newEnd, activity.getEndTime());
        boolean signupChanged = !Objects.equals(newSignupStart, activity.getSignupStartTime())
                || !Objects.equals(newSignupEnd, activity.getSignupEndTime());
        if(timeChanged || dto.getMaxParticipants()!=null || newLocation!=null)
            bookings.sync(activity,newStart,newEnd,dto.getMaxParticipants()==null?activity.getMaxParticipants():dto.getMaxParticipants(),
                    newLocation==null?activity.getLocation():newLocation,reason);
        if (timeChanged || signupChanged) {
            validateTimes(newStart, newEnd, newSignupStart, newSignupEnd);
            // D4：进行中活动只允许延长结束时间，且开始时间/报名时间窗不可调整。
            validateInProgressTimeChange(activity, newStart, newEnd, newSignupStart, newSignupEnd);
            // 关键信息变更中的活动时间调整与延期共用 applyTimeChange：
            // 冲突报名自动取消、无冲突报名转待确认，不再「直接改时间 + 只做一次性检查」。
            timeResult = applyTimeChange(activity, newStart, newEnd, newSignupStart, newSignupEnd,
                    reason, CHANGE_KEY, "活动时间调整", "已调整为", batchNo);
            autoCancelledIds = timeResult.getAutoCancelledIds();
            changed = true;
        }

        // ---------- 人数上限（禁止低于当前有效报名人数） ----------
        Integer newMax = dto.getMaxParticipants();
        if (newMax != null && !Objects.equals(newMax, activity.getMaxParticipants())) {
            validateMaxParticipants(newMax);
            // 时间调整会把 status=1 转为待确认；此处若再查 status=1 会得到 0，
            // 导致「人数上限不得低于当前有效报名」校验被静默绕过。
            // 口径：变更前的有效报名，排除因时间冲突已被自动取消的记录。
            long validCount = (long) validBeforeChange.size() - autoCancelledIds.size();
            if (newMax > ActivityStatus.MAX_PARTICIPANTS_UNLIMITED && newMax < validCount) {
                throw new BusinessException("变更后人数上限（" + newMax + "）不能小于当前有效报名人数（"
                        + validCount + "）");
            }
            activityMapper.updateMaxParticipants(id, newMax);
            writeChange(id, batchNo, CHANGE_KEY, "max_participants",
                    activity.getMaxParticipants(), newMax, reason);
            changed = true;
        }

        // ---------- 报名条件 ----------
        // 条件列表非 null 不等于条件发生变化：只有 applyConditionChange 返回 true
        // （集合内容真的不同）才触发资格复核和「报名条件已调整」通知。
        boolean majorChanged = applyConditionChange(id, batchNo, reason, dto.getMajorIds(), "major_condition",
                activityMapper.selectMajorConditionIds(id),
                ids -> {
                    if (ids != null && !ids.isEmpty()) {
                        validateRefs("专业", ids, activityMapper.countMajors(ids));
                    }
                },
                () -> activityMapper.deleteMajorConditions(id),
                ids -> activityMapper.insertMajorConditions(id, ids));

        boolean gradeChanged = applyConditionChange(id, batchNo, reason, dto.getGradeIds(), "grade_condition",
                activityMapper.selectGradeConditionIds(id),
                ids -> {
                    if (ids != null && !ids.isEmpty()) {
                        validateRefs("年级", ids, activityMapper.countGrades(ids));
                    }
                },
                () -> activityMapper.deleteGradeConditions(id),
                ids -> activityMapper.insertGradeConditions(id, ids));

        boolean classChanged = applyConditionChange(id, batchNo, reason, dto.getClassIds(), "class_condition",
                activityMapper.selectClassConditionIds(id),
                ids -> {
                    if (ids != null && !ids.isEmpty()) {
                        validateRefs("班级", ids, activityMapper.countClasses(ids));
                    }
                },
                () -> activityMapper.deleteClassConditions(id),
                ids -> activityMapper.insertClassConditions(id, ids));

        boolean skillChanged = applyConditionChange(id, batchNo, reason, dto.getSkillIds(), "skill_condition",
                activityMapper.selectSkillConditionIds(id),
                ids -> {
                    if (ids != null && !ids.isEmpty()) {
                        validateRefs("技能标签", ids, activityMapper.countSkillTags(ids));
                    }
                },
                () -> activityMapper.deleteSkillConditions(id),
                ids -> activityMapper.insertSkillConditions(id, ids));

        boolean conditionsChanged = majorChanged || gradeChanged || classChanged || skillChanged;
        changed |= conditionsChanged;

        if (!changed) {
            throw new BusinessException("未检测到关键信息变更");
        }

        // ---------- 影响评估：时间影响已由 applyTimeChange 按统一延期规则处理 ----------
        // 条件收紧校验使用「时间调整前」的有效报名：时间调整已把它们转为待确认，
        // 若此时再按 status=1 查询会得到空集合，导致条件收紧被静默跳过。
        // 因时间冲突被自动取消的报名不再参与条件校验。
        List<AffectedRegistrationVO> valid =
                registrationMapper.selectAffectedRegistrations(id, RegistrationStatus.REGISTERED);

        if (conditionsChanged) {
            int invalidCount = 0;
            for (AffectedRegistrationVO reg : validBeforeChange) {
                if (autoCancelledIds.contains(reg.getRegistrationId())) {
                    continue;
                }
                if (!registrationService.findQualificationFailures(id, toStudent(reg)).isEmpty()) {
                    invalidCount++;
                }
            }
            if (invalidCount > 0) {
                throw new BusinessException("变更后的报名条件将导致 " + invalidCount
                        + " 名已报名学生不再符合条件，请先调整报名名单后再变更");
            }
        }

        // ---------- 通知受影响学生 ----------
        // D5：本次操作的全部变更确定后，先按 userId 汇总接收者，再发送。
        // 时间调整导致的「待确认 / 自动取消」通知与地点、人数、条件等变更合并为同一条；
        // 已签到学生的报名状态不变，只按普通关键信息变更通知处理。
        List<String> summary = new ArrayList<>();
        List<String> otherChanges = new ArrayList<>();
        if (newLocation != null && !Objects.equals(newLocation, activity.getLocation())) {
            String item = "地点调整为「" + newLocation + "」";
            summary.add(item);
            otherChanges.add(item);
        }
        if (timeChanged) {
            summary.add("活动时间调整为 " + CHANGE_TIME_FORMAT.format(newStart)
                    + " ~ " + CHANGE_TIME_FORMAT.format(newEnd));
        }
        if (signupChanged) {
            String item = "报名时间调整为 " + formatTime(newSignupStart)
                    + " ~ " + formatTime(newSignupEnd);
            summary.add(item);
            otherChanges.add(item);
        }
        if (newMax != null && !Objects.equals(newMax, activity.getMaxParticipants())) {
            String item = "人数上限调整为 " + (newMax == 0 ? "不限" : newMax + " 人");
            summary.add(item);
            otherChanges.add(item);
        }
        if (conditionsChanged) {
            summary.add("报名条件已调整");
            otherChanges.add("报名条件已调整");
        }
        if (!summary.isEmpty()) {
            Map<Long, NoticePlan> plans = new LinkedHashMap<>();
            String otherText = otherChanges.isEmpty() ? ""
                    : "本次其他变更：" + String.join("；", otherChanges) + "。";

            if (timeResult != null) {
                for (TimeChangeOutcome outcome : timeResult.getOutcomes()) {
                    if (outcome.getUserId() == null) {
                        continue;
                    }
                    if (outcome.isAutoCancelled()) {
                        putPlan(plans, outcome.getUserId(), new NoticePlan(
                                NoticeType.REGISTRATION_AUTO_CANCELLED,
                                timeResult.getOperationLabel() + "报名自动取消",
                                "活动《" + activity.getActivityName() + "》"
                                        + timeResult.getTimeChangeVerb() + " " + timeResult.getPeriod()
                                        + "，与您的" + outcome.getTarget() + "冲突，报名已自动取消。"
                                        + "变更原因：" + reason + "。" + otherText));
                    } else {
                        putPlan(plans, outcome.getUserId(), new NoticePlan(
                                NoticeType.REGISTRATION_PENDING_CONFIRM,
                                timeResult.getOperationLabel() + "待确认",
                                "活动《" + activity.getActivityName() + "》"
                                        + timeResult.getTimeChangeVerb() + " " + timeResult.getPeriod()
                                        + "。您的报名已转为待确认，请及时确认是否继续参加。"
                                        + "变更原因：" + reason + "。" + otherText));
                    }
                }
            }

            // 待确认报名同样需要知道地点/人数/条件等关键信息变化；
            // 已在时间调整通知中出现的用户不再重复接收 ACTIVITY_CHANGED。
            List<AffectedRegistrationVO> affected = new ArrayList<>(valid);
            affected.addAll(registrationMapper.selectAffectedRegistrations(
                    id, RegistrationStatus.PENDING_CONFIRM));
            String changedContent = "活动《" + activity.getActivityName() + "》关键信息已变更："
                    + String.join("；", summary) + "。变更原因：" + reason + "。";
            for (AffectedRegistrationVO reg : affected) {
                if (reg.getUserId() != null && !plans.containsKey(reg.getUserId())) {
                    plans.put(reg.getUserId(), new NoticePlan(NoticeType.ACTIVITY_CHANGED,
                            "活动信息变更通知", changedContent));
                }
            }
            sendPlans(plans, "ACTIVITY", id);
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.activity.fund.ExecutionService execution;

    @Override
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void archive(Long id) {
        Activity activity = requireWritableForUpdate(id);
        int status = activity.getStatus();
        if (status != ActivityStatus.ENDED && status != ActivityStatus.CANCELLED) {
            throw new BusinessException("仅已结束或已取消的活动可归档");
        }
        execution.requireArchive(activity);
        String reason = "活动数据整理完成后归档";
        String batchNo = newBatchNo();
        List<AffectedRegistrationVO> pending =
                registrationMapper.selectAffectedRegistrations(id, RegistrationStatus.PENDING_CONFIRM);

        writeChange(id, batchNo, CHANGE_ARCHIVE, "status", status, ActivityStatus.ARCHIVED, reason);
        // D9：归档操作本身不发送任何学生通知。归档触发的待确认报名自动取消是独立的
        // 数据清理事件，通知矩阵明确为静默，不得伪装成“活动取消”或“报名自动取消”通知。
        if (!pending.isEmpty()) {
            // 归档后活动进入只读状态，遗留待确认报名已无法确认或取消，必须在同一事务内清理。
            registrationMapper.autoCancelPendingByActivity(id,
                    truncate("活动已归档，待确认报名自动取消", 200));
            writeChange(id, batchNo, CHANGE_ARCHIVE, "pending_registration_status",
                    pending.size(), 0, reason);
        }
        activityMapper.updateArchive(id, ActivityStatus.ARCHIVED, LocalDateTime.now());
        execution.freeze(id);
    }

    @Override
    public ActivityStatsVO stats() {
        ActivityQuery query = new ActivityQuery();
        organizations.applyScope(query);
        ActivityStatsVO vo = activityMapper.selectStats(query);
        return vo != null ? vo : new ActivityStatsVO();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActivityChangeVO> changes(Long id) {
        ActivityVO vo = activityMapper.selectActivityVOById(id);
        if (vo == null) {
            throw new BusinessException("活动不存在");
        }
        organizations.read(vo);
        if (!Boolean.TRUE.equals(vo.getManagementAllowed()))
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看活动变更记录");
        return activityMapper.selectChangeLogsByActivityId(id);
    }

    // ---------- 关键信息变更辅助 ----------

    /** 条件维度变更；返回是否发生变化 */
    private boolean applyConditionChange(Long activityId, String batchNo, String reason,
                                         List<Long> dtoIds, String fieldName, List<Long> oldIds,
                                         java.util.function.Consumer<List<Long>> validator,
                                         Runnable clear,
                                         java.util.function.Consumer<List<Long>> insert) {
        if (dtoIds == null) {
            return false;
        }
        List<Long> newIds = dtoIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (new HashSet<>(oldIds).equals(new HashSet<>(newIds))) {
            return false;
        }
        validator.accept(newIds);
        clear.run();
        if (!newIds.isEmpty()) {
            insert.accept(newIds);
        }
        writeChange(activityId, batchNo, CHANGE_KEY, fieldName, oldIds, newIds, reason);
        return true;
    }

    private StudentVO toStudent(AffectedRegistrationVO reg) {
        StudentVO student = new StudentVO();
        student.setId(reg.getStudentId());
        student.setMajorId(reg.getMajorId());
        student.setGradeId(reg.getGradeId());
        student.setClassId(reg.getClassId());
        return student;
    }

    // ---------- 变更历史 ----------

    private String newBatchNo() {
        return "B" + BATCH_FORMAT.format(LocalDateTime.now()) + "-"
                + UUID.randomUUID().toString().substring(0, 8);
    }

    private void writeIfChanged(Long activityId, String batchNo, String changeType, String field,
                                Object oldValue, Object newValue, String reason) {
        if (!Objects.equals(oldValue, newValue)) {
            writeChange(activityId, batchNo, changeType, field, oldValue, newValue, reason);
        }
    }

    private void writeChange(Long activityId, String batchNo, String changeType, String field,
                             Object oldValue, Object newValue, String reason) {
        ActivityChangeLog log = new ActivityChangeLog();
        log.setActivityId(activityId);
        log.setBatchNo(batchNo);
        log.setChangeType(changeType);
        log.setFieldName(field);
        log.setOldValue(truncate(formatValue(oldValue), 1000));
        log.setNewValue(truncate(formatValue(newValue), 1000));
        log.setReason(truncate(reason, 500));
        log.setOperatorId(SecurityUtils.getUserId());
        if(activityMapper.insertChangeLog(log)!=1 && "APPLICATION_GENERATED".equals(changeType))
            throw new BusinessException("立项生成记录写入失败");
    }

    private String formatValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime) {
            return CHANGE_TIME_FORMAT.format((LocalDateTime) value);
        }
        if (value instanceof List) {
            List<?> list = (List<?>) value;
            if (list.isEmpty()) {
                return "（空）";
            }
            return list.stream().map(String::valueOf).collect(Collectors.joining(","));
        }
        return String.valueOf(value);
    }

    private String formatTime(LocalDateTime time) {
        return time == null ? "不限" : CHANGE_TIME_FORMAT.format(time);
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }

    private String conflictTarget(ConflictVO conflict) {
        if (ConflictVO.TYPE_COURSE.equals(conflict.getType())) {
            return "课程《" + conflict.getName() + "》";
        }
        return "已报名活动《" + conflict.getName() + "》";
    }

    private List<Long> distinctUserIds(List<AffectedRegistrationVO> registrations) {
        Set<Long> ids = new LinkedHashSet<>();
        for (AffectedRegistrationVO reg : registrations) {
            if (reg.getUserId() != null) {
                ids.add(reg.getUserId());
            }
        }
        return new ArrayList<>(ids);
    }

    /**
     * 延期通知：时间调整结果中每名学生只有一条记录，按 userId 去重后发送。
     * 已签到学生已被 applyTimeChange 跳过，不会产生通知。
     */
    private void sendPostponeNotices(Activity activity, TimeChangeResult result, String reason) {
        if (result == null || result.getOutcomes().isEmpty()) {
            return;
        }
        Map<Long, NoticePlan> plans = new LinkedHashMap<>();
        for (TimeChangeOutcome outcome : result.getOutcomes()) {
            if (outcome.getUserId() == null) {
                continue;
            }
            if (outcome.isAutoCancelled()) {
                putPlan(plans, outcome.getUserId(), new NoticePlan(
                        NoticeType.REGISTRATION_AUTO_CANCELLED,
                        result.getOperationLabel() + "报名自动取消",
                        "活动《" + activity.getActivityName() + "》" + result.getTimeChangeVerb() + " "
                                + result.getPeriod() + "，与您的" + outcome.getTarget()
                                + "冲突，报名已自动取消。" + result.getOperationLabel()
                                + "原因：" + reason + "。"));
            } else {
                putPlan(plans, outcome.getUserId(), new NoticePlan(
                        NoticeType.REGISTRATION_PENDING_CONFIRM,
                        result.getOperationLabel() + "待确认",
                        "活动《" + activity.getActivityName() + "》" + result.getTimeChangeVerb() + " "
                                + result.getPeriod() + "，原因：" + reason
                                + "。您的报名已转为待确认，请及时确认是否继续参加。"));
            }
        }
        sendPlans(plans, "ACTIVITY", activity.getId());
    }

    /**
     * 同一业务操作中每名 userId 只发送一条通知。
     * putPlan 遇到重复接收者时只合并正文，不新增第二条记录。
     *
     * <p>通知矩阵：</p>
     * <ul>
     *   <li>取消活动：有效报名 → ACTIVITY_CANCELLED；待确认 → REGISTRATION_AUTO_CANCELLED；
     *       管理员取消他人活动时的创建人 → ACTIVITY_CANCELLED（与学生身份合并）。</li>
     *   <li>延期：冲突自动取消 → REGISTRATION_AUTO_CANCELLED；无冲突 → REGISTRATION_PENDING_CONFIRM；
     *       已签到 → 不产生通知。</li>
     *   <li>关键信息变更：时间调整导致的状态通知优先，地点/人数/条件等变更合并进同一条；
     *       其余有效/待确认报名 → ACTIVITY_CHANGED。</li>
     *   <li>归档：不发送任何学生通知；归档触发的待确认自动取消同样静默处理。</li>
     * </ul>
     */
    private void sendPlans(Map<Long, NoticePlan> plans, String bizType, Long bizId) {
        for (Map.Entry<Long, NoticePlan> entry : plans.entrySet()) {
            NoticePlan plan = entry.getValue();
            noticeService.sendAfterCommit(entry.getKey(), plan.getNoticeType(), plan.getTitle(),
                    plan.getContent(), bizType, bizId);
        }
    }

    private void putPlan(Map<Long, NoticePlan> plans, Long userId, NoticePlan plan) {
        if (userId == null) {
            return;
        }
        NoticePlan existing = plans.get(userId);
        if (existing == null) {
            plans.put(userId, plan);
        } else {
            existing.append(plan.getContent());
        }
    }

    private void fillParticipation(List<ActivityVO> rows) {
        var ids=rows.stream().filter(ActivityVO::isForceParticipation).map(ActivityVO::getId).toList();
        if (ids.isEmpty()) return;
        var labels=activityMapper.targetLabels(ids).stream()
                .collect(Collectors.groupingBy(ActivityMapper.TargetLabel::activityId));
        var mine=SecurityUtils.hasRole("STUDENT")
                ? new HashSet<>(registrationMapper.myForced(SecurityUtils.getUserId(),ids)) : Set.<Long>of();
        for (var row:rows) {
            row.participationScopes=labels.getOrDefault(row.getId(),List.of());
            row.automaticallyRegistered=mine.contains(row.getId());
        }
    }

    private Activity copyWithTimes(Activity source, LocalDateTime start, LocalDateTime end) {
        Activity copy = new Activity();
        copy.setId(source.getId());
        copy.setAttendanceMode(source.getAttendanceMode());
        copy.setForceParticipation(source.isForceParticipation());
        copy.setActivityName(source.getActivityName());
        copy.setStartTime(start);
        copy.setEndTime(end);
        return copy;
    }

    // ---------- 权限 ----------

    /**
     * 写操作（事务内）：先锁定活动行再读取状态，串行化取消/延期/关键信息变更/归档/提交/编辑。
     *
     * <p>没有行锁时，两个并发请求会同时读到旧状态：可能重复写变更历史与通知，
     * 或与定时任务（已发布→进行中/已结束）竞争后作用在过期状态上。锁定后，
     * 后到事务会读到先到事务已提交的状态并重新执行状态校验。</p>
     */
    private Activity requireWritableForUpdate(Long id) {return requireWritableForUpdate(id,false);}

    private Activity requireWritableForUpdate(Long id,boolean editing) {
        Activity activity = activityMapper.selectByIdForUpdate(id);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        if(editing && com.xingong.activitymanage.common.security.DynamicAccess.custom(SecurityUtils.getLoginUser().activeWorkspace))
            organizations.requireCustomEditor(activity);
        else organizations.requireWrite(activity);
        if(activity.getStatus()==ActivityStatus.DRAFT && activityMapper.approvedSource(id))
            throw new BusinessException("立项已通过，活动待负责人确认发布，不能修改或重复送审");
        return activity;
    }

    // ---------- 校验 ----------

    private void requireTypeExists(Long typeId) {
        if (typeId == null || activityTypeMapper.selectById(typeId) == null) {
            throw new BusinessException("活动类型不存在");
        }
    }

    /** 新活动/切换类型时只能选择启用中的活动类型 */
    private void requireEnabledType(Long typeId) {
        ActivityType type = typeId == null ? null : activityTypeMapper.selectById(typeId);
        if (type == null) {
            throw new BusinessException("活动类型不存在");
        }
        if (type.getStatus() != null && type.getStatus() == 0) {
            throw new BusinessException("该活动类型已停用，请选择其他类型");
        }
    }

    private void validateMaxParticipants(Integer maxParticipants) {
        if (maxParticipants != null && maxParticipants < 0) {
            throw new BusinessException("最大参与人数不能为负数");
        }
    }

    /**
     * 活动是否已开始：状态已是进行中，或 start_time 已到/已过。
     *
     * <p>与结束边界相同，状态与时间同时判断，避免定时任务延迟期间把已开始的活动
     * 继续当作「未开始」而允许修改开始时间。</p>
     */
    private boolean hasStarted(Activity activity) {
        if (activity.getStatus() != null && activity.getStatus() == ActivityStatus.IN_PROGRESS) {
            return true;
        }
        return activity.getStartTime() != null
                && !LocalDateTime.now().isBefore(activity.getStartTime());
    }

    /**
     * D4：进行中活动只允许延长结束时间。
     *
     * <p>开始时间、报名时间窗均不可再调整；结束时间可以延长，但不得缩短。
     * 已发布（未开始）活动不受此限制，继续沿用原有合法时间修改能力。</p>
     */
    private void validateInProgressTimeChange(Activity activity, LocalDateTime newStart,
                                              LocalDateTime newEnd, LocalDateTime newSignupStart,
                                              LocalDateTime newSignupEnd) {
        // 状态与开始时间同时判断：定时任务最长 60 秒延迟期间，已到开始时间的活动
        // 仍可能是「已发布」，不能借此窗口修改开始时间。尚未开始的已发布活动不受限制。
        if (!hasStarted(activity)) {
            return;
        }
        if (!Objects.equals(newStart, activity.getStartTime())) {
            throw new BusinessException("活动已开始，开始时间不可修改");
        }
        if (!Objects.equals(newSignupStart, activity.getSignupStartTime())
                || !Objects.equals(newSignupEnd, activity.getSignupEndTime())) {
            throw new BusinessException("活动已开始，报名时间不可调整");
        }
        LocalDateTime oldEnd = activity.getEndTime();
        if (newEnd != null && oldEnd != null
                && !Objects.equals(newEnd, oldEnd) && !newEnd.isAfter(oldEnd)) {
            throw new BusinessException("活动已开始，结束时间只能延长");
        }
    }

    private void validateTimes(LocalDateTime startTime, LocalDateTime endTime,
                               LocalDateTime signupStartTime, LocalDateTime signupEndTime) {
        if (endTime != null && startTime != null && !endTime.isAfter(startTime)) {
            throw new BusinessException("结束时间必须晚于开始时间");
        }
        if (signupStartTime != null && signupEndTime != null && !signupEndTime.isAfter(signupStartTime)) {
            throw new BusinessException("报名截止时间不能早于报名开始时间");
        }
        if (signupEndTime != null && startTime != null && signupEndTime.isAfter(startTime)) {
            throw new BusinessException("报名截止时间不能晚于活动开始时间");
        }
    }

    private void validateRefs(String name, List<Long> ids, long count) {
        if (count != ids.size()) {
            throw new BusinessException("存在无效的" + name);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** 兴趣标签去重；空数组保留为“清空”语义，null 表示不修改 */
    private List<Long> normalizeInterestTagIds(List<Long> ids) {
        if (ids == null) {
            return null;
        }
        return ids.stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * 活动兴趣标签只接受 tag_type=1。
     * 新增关联必须是审核通过且启用的公共标签；编辑时已关联的停用标签允许保留。
     */
    private void validateActivityInterestTags(List<Long> ids, List<Long> currentIds) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        validateRefs("活动兴趣标签", ids, activityMapper.countInterestTags(ids));
        List<Long> current = currentIds == null ? java.util.Collections.emptyList() : currentIds;
        List<Long> added = ids.stream()
                .filter(item -> !current.contains(item))
                .collect(Collectors.toList());
        if (!added.isEmpty()
                && activityMapper.countPublicInterestTags(added) != added.size()) {
            throw new BusinessException("存在未审核或已停用的兴趣标签，不能新增选择");
        }
    }

    /** 草稿编辑：null 不修改，空数组清空；其余覆盖式替换 */
    private void replaceInterestTags(Long activityId, List<Long> rawIds) {
        List<Long> ids = normalizeInterestTagIds(rawIds);
        if (ids == null) {
            return;
        }
        List<Long> current = activityMapper.selectInterestTagIds(activityId);
        validateActivityInterestTags(ids, current);
        activityMapper.deleteInterestTags(activityId);
        if (!ids.isEmpty()) {
            activityMapper.insertInterestTags(activityId, ids);
        }
    }

    private List<Long> normalize(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return null;
        }
        List<Long> distinct = ids.stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        return distinct.isEmpty() ? null : distinct;
    }

    private ActivityConditionVO buildConditions(Long activityId) {
        ActivityConditionVO vo = new ActivityConditionVO();
        vo.setMajorIds(activityMapper.selectMajorConditionIds(activityId));
        vo.setGradeIds(activityMapper.selectGradeConditionIds(activityId));
        vo.setClassIds(activityMapper.selectClassConditionIds(activityId));
        vo.setSkillIds(activityMapper.selectSkillConditionIds(activityId));
        // 同时给出名称：详情页据此直接展示，无需再调仅 ADMIN 可用的字典接口
        vo.setMajorNames(activityMapper.selectMajorConditionNames(activityId));
        vo.setGradeNames(activityMapper.selectGradeConditionNames(activityId));
        vo.setClassNames(activityMapper.selectClassConditionNames(activityId));
        vo.setSkillNames(activityMapper.selectSkillConditionNames(activityId));
        vo.setSkillTagDetails(activityMapper.selectSkillConditionTags(activityId));
        return vo;
    }

    // ---------- 通知接收者与时间调整结果 ----------

    /**
     * 单条通知计划。同一业务操作中按 userId 只保留一份，重复内容合并进正文。
     */
    private static final class NoticePlan {
        private final String noticeType;
        private final String title;
        private String content;

        private NoticePlan(String noticeType, String title, String content) {
            this.noticeType = noticeType;
            this.title = title;
            this.content = content;
        }

        private String getNoticeType() {
            return noticeType;
        }

        private String getTitle() {
            return title;
        }

        private String getContent() {
            return content;
        }

        private void append(String extra) {
            if (extra != null && !extra.isEmpty()) {
                this.content = this.content + extra;
            }
        }
    }

    /** 时间调整对一名学生的影响；userId 可能为空（跳过通知），用于调用方合并通知。 */
    private static final class TimeChangeOutcome {
        private final Long userId;
        private final boolean autoCancelled;
        private final String target;

        private TimeChangeOutcome(Long userId, boolean autoCancelled, String target) {
            this.userId = userId;
            this.autoCancelled = autoCancelled;
            this.target = target;
        }

        private Long getUserId() {
            return userId;
        }

        private boolean isAutoCancelled() {
            return autoCancelled;
        }

        private String getTarget() {
            return target;
        }
    }

    /** 时间调整落库后的结果，供调用方在全部变更完成后统一构造通知。 */
    private static final class TimeChangeResult {
        private final Set<Long> autoCancelledIds;
        private final List<TimeChangeOutcome> outcomes;
        private final String period;
        private final String operationLabel;
        private final String timeChangeVerb;

        private TimeChangeResult(Set<Long> autoCancelledIds, List<TimeChangeOutcome> outcomes,
                                 String period, String operationLabel, String timeChangeVerb) {
            this.autoCancelledIds = autoCancelledIds;
            this.outcomes = outcomes;
            this.period = period;
            this.operationLabel = operationLabel;
            this.timeChangeVerb = timeChangeVerb;
        }

        private static TimeChangeResult unchanged() {
            return new TimeChangeResult(Set.of(), List.of(), null, null, null);
        }

        private Set<Long> getAutoCancelledIds() {
            return autoCancelledIds;
        }

        private List<TimeChangeOutcome> getOutcomes() {
            return outcomes;
        }

        private String getPeriod() {
            return period;
        }

        private String getOperationLabel() {
            return operationLabel;
        }

        private String getTimeChangeVerb() {
            return timeChangeVerb;
        }
    }
    private void clearRequirements(Long id) {
        activityMapper.deleteMajorConditions(id);
        activityMapper.deleteGradeConditions(id);
        activityMapper.deleteClassConditions(id);
        activityMapper.deleteSkillConditions(id);
    }
}
