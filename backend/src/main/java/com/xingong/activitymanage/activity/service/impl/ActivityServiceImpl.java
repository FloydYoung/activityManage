package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.dto.ActivityAuditDTO;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.dto.ActivityConditionDTO;
import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityAudit;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.ActivityTypeMapper;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.service.TagService;
import com.xingong.activitymanage.activity.vo.ActivityConditionOptionVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionVO;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.mapper.GradeMapper;
import com.xingong.activitymanage.system.mapper.MajorMapper;
import com.xingong.activitymanage.system.mapper.StudentClassMapper;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 活动服务实现（状态机、权限、业务校验集中于此）
 */
@Service
public class ActivityServiceImpl implements ActivityService {

    private final ActivityMapper activityMapper;
    private final ActivityTypeMapper activityTypeMapper;
    private final MajorMapper majorMapper;
    private final GradeMapper gradeMapper;
    private final StudentClassMapper studentClassMapper;
    private final TagService tagService;

    public ActivityServiceImpl(ActivityMapper activityMapper, ActivityTypeMapper activityTypeMapper,
                               MajorMapper majorMapper, GradeMapper gradeMapper,
                               StudentClassMapper studentClassMapper, TagService tagService) {
        this.activityMapper = activityMapper;
        this.activityTypeMapper = activityTypeMapper;
        this.majorMapper = majorMapper;
        this.gradeMapper = gradeMapper;
        this.studentClassMapper = studentClassMapper;
        this.tagService = tagService;
    }

    @Override
    @Transactional
    public Long create(ActivityCreateDTO dto) {
        requireTypeExists(dto.getTypeId());
        validateMaxParticipants(dto.getMaxParticipants());
        validateTimes(dto.getStartTime(), dto.getEndTime(), dto.getSignupStartTime(), dto.getSignupEndTime());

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
        activity.setCreatorId(SecurityUtils.getUserId());
        activityMapper.insert(activity);
        return activity.getId();
    }

    @Override
    public void update(Long id, ActivityUpdateDTO dto) {
        Activity activity = requireWritable(id);
        int status = activity.getStatus();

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
            requireTypeExists(dto.getTypeId());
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
            activityMapper.update(update);
        } else if (status == ActivityStatus.PUBLISHED || status == ActivityStatus.IN_PROGRESS) {
            Activity update = new Activity();
            update.setId(id);
            update.setDescription(dto.getDescription());
            update.setLocation(dto.getLocation());
            activityMapper.updatePartial(update);
        } else {
            throw new BusinessException("当前状态不可编辑");
        }
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Activity activity = requireWritable(id);
        if (activity.getStatus() != ActivityStatus.DRAFT) {
            throw new BusinessException("仅草稿状态的活动可删除");
        }
        activityMapper.deleteMajorConditions(id);
        activityMapper.deleteGradeConditions(id);
        activityMapper.deleteClassConditions(id);
        activityMapper.deleteSkillConditions(id);
        activityMapper.deleteAuditsByActivityId(id);
        activityMapper.deleteById(id);
    }

    @Override
    public PageResult<ActivityVO> page(ActivityQuery query) {
        applyScope(query);
        List<ActivityVO> list = activityMapper.selectActivityList(query);
        long total = activityMapper.countActivity(query);
        return PageResult.of(list, total);
    }

    @Override
    public ActivityDetailVO getDetail(Long id) {
        ActivityVO vo = activityMapper.selectActivityVOById(id);
        if (vo == null) {
            throw new BusinessException("活动不存在");
        }
        checkReadable(vo);
        ActivityDetailVO detail = new ActivityDetailVO();
        BeanUtils.copyProperties(vo, detail);
        detail.setConditions(buildConditions(id));
        detail.setAudits(activityMapper.selectAuditsByActivityId(id));
        return detail;
    }

    @Override
    public ActivityConditionVO getConditions(Long id) {
        ActivityVO vo = activityMapper.selectActivityVOById(id);
        if (vo == null) {
            throw new BusinessException("活动不存在");
        }
        checkReadable(vo);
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
        Activity activity = requireWritable(id);
        if (activity.getStatus() != ActivityStatus.DRAFT) {
            throw new BusinessException("仅草稿状态可编辑报名条件");
        }

        List<Long> majorIds = normalize(dto.getMajorIds());
        List<Long> gradeIds = normalize(dto.getGradeIds());
        List<Long> classIds = normalize(dto.getClassIds());
        List<Long> skillIds = normalize(dto.getSkillIds());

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
        }

        activityMapper.deleteMajorConditions(id);
        activityMapper.deleteGradeConditions(id);
        activityMapper.deleteClassConditions(id);
        activityMapper.deleteSkillConditions(id);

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
    public void submit(Long id) {
        Activity activity = requireWritable(id);
        if (activity.getStatus() != ActivityStatus.DRAFT) {
            throw new BusinessException("仅草稿状态的活动可提交审核");
        }
        activityMapper.updateStatus(id, ActivityStatus.PENDING);
    }

    @Override
    @Transactional
    public void audit(Long id, ActivityAuditDTO dto) {
        Activity activity = activityMapper.selectById(id);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        if (activity.getStatus() != ActivityStatus.PENDING) {
            throw new BusinessException("仅待审核状态的活动可审核");
        }
        boolean approved = Boolean.TRUE.equals(dto.getApproved());
        if (!approved && isBlank(dto.getRemark())) {
            throw new BusinessException("驳回原因不能为空");
        }

        int newStatus = approved ? ActivityStatus.PUBLISHED : ActivityStatus.DRAFT;
        activityMapper.updateStatus(id, newStatus);

        ActivityAudit audit = new ActivityAudit();
        audit.setActivityId(id);
        audit.setAuditorId(SecurityUtils.getUserId());
        audit.setAuditResult(approved ? ActivityStatus.AUDIT_APPROVED : ActivityStatus.AUDIT_REJECTED);
        audit.setRejectReason(approved ? null : dto.getRemark());
        activityMapper.insertAudit(audit);
    }

    @Override
    public void cancel(Long id, ActivityCancelDTO dto) {
        Activity activity = requireWritable(id);
        int status = activity.getStatus();
        if (status != ActivityStatus.PUBLISHED && status != ActivityStatus.IN_PROGRESS) {
            throw new BusinessException("仅已发布或进行中的活动可取消");
        }
        activityMapper.updateCancel(id, ActivityStatus.CANCELLED, dto.getCancelReason());
    }

    // ---------- 权限 ----------

    /** 写操作：管理员可操作全部；负责人仅可操作自己创建的活动 */
    private Activity requireWritable(Long id) {
        Activity activity = activityMapper.selectById(id);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        if (!SecurityUtils.hasRole(Constants.ROLE_ADMIN)
                && !Objects.equals(activity.getCreatorId(), SecurityUtils.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权操作该活动");
        }
        return activity;
    }

    /** 读操作：管理员可见全部；负责人仅可见自己创建的；学生仅可见已发布及以上 */
    private void checkReadable(ActivityVO vo) {
        if (SecurityUtils.hasRole(Constants.ROLE_ADMIN)) {
            return;
        }
        if (SecurityUtils.hasRole(Constants.ROLE_ACTIVITY_OWNER)) {
            if (Objects.equals(vo.getCreatorId(), SecurityUtils.getUserId())) {
                return;
            }
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动");
        }
        // 学生
        if (vo.getStatus() != null && vo.getStatus() >= ActivityStatus.PUBLISHED) {
            return;
        }
        throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动");
    }

    private void applyScope(ActivityQuery query) {
        if (SecurityUtils.hasRole(Constants.ROLE_ADMIN)) {
            return;
        }
        if (SecurityUtils.hasRole(Constants.ROLE_ACTIVITY_OWNER)) {
            query.setCreatorId(SecurityUtils.getUserId());
            query.setMinStatus(null);
            return;
        }
        // 学生
        query.setMinStatus(ActivityStatus.PUBLISHED);
        query.setCreatorId(null);
    }

    // ---------- 校验 ----------

    private void requireTypeExists(Long typeId) {
        if (typeId == null || activityTypeMapper.selectById(typeId) == null) {
            throw new BusinessException("活动类型不存在");
        }
    }

    private void validateMaxParticipants(Integer maxParticipants) {
        if (maxParticipants != null && maxParticipants < 0) {
            throw new BusinessException("最大参与人数不能为负数");
        }
    }

    private void validateTimes(LocalDateTime startTime, LocalDateTime endTime,
                               LocalDateTime signupStartTime, LocalDateTime signupEndTime) {
        if (endTime != null && startTime != null && !endTime.isAfter(startTime)) {
            throw new BusinessException("结束时间必须晚于开始时间");
        }
        if (signupStartTime != null && signupEndTime != null && signupEndTime.isBefore(signupStartTime)) {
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
        return vo;
    }
}
