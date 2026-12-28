package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.EvaluationCreateDTO;
import com.xingong.activitymanage.activity.dto.EvaluationQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.Evaluation;
import com.xingong.activitymanage.activity.entity.Registration;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.AttendanceMapper;
import com.xingong.activitymanage.activity.mapper.EvaluationMapper;
import com.xingong.activitymanage.activity.mapper.RegistrationMapper;
import com.xingong.activitymanage.activity.service.EvaluationService;
import com.xingong.activitymanage.activity.vo.EvaluationRatingCountVO;
import com.xingong.activitymanage.activity.vo.EvaluationStatsVO;
import com.xingong.activitymanage.activity.vo.EvaluationVO;
import com.xingong.activitymanage.activity.vo.MyEvaluationVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 活动评价服务实现
 */
@Service
public class EvaluationServiceImpl implements EvaluationService {

    private static final int REGISTRATION_REGISTERED = 1;

    private final EvaluationMapper evaluationMapper;
    private final ActivityMapper activityMapper;
    private final ActivityOrganizationService organizations;
    private final RegistrationMapper registrationMapper;
    private final AttendanceMapper attendanceMapper;
    private final StudentMapper studentMapper;

    public EvaluationServiceImpl(EvaluationMapper evaluationMapper,
                                 ActivityMapper activityMapper, ActivityOrganizationService organizations,
                                 RegistrationMapper registrationMapper,
                                 AttendanceMapper attendanceMapper,
                                 StudentMapper studentMapper) {
        this.evaluationMapper = evaluationMapper;
        this.activityMapper = activityMapper;
        this.organizations = organizations;
        this.registrationMapper = registrationMapper;
        this.attendanceMapper = attendanceMapper;
        this.studentMapper = studentMapper;
    }

    @Override
    @Transactional
    public void create(Long activityId, EvaluationCreateDTO dto) {
        // 1. 登录校验（不读库，避免在取得活动行锁前建立一致性读快照）
        Long userId = SecurityUtils.getUserId();
        if (userId == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "请先登录");
        }
        // 2. 活动。必须在任何普通 SELECT 之前锁定活动行：与取消/归档、延期/确认并发时，
        //    后到事务必须看到最新状态。若先执行普通 SELECT，REPEATABLE READ 会建立旧快照，
        //    加锁等待结束后仍按旧报名状态（如 status=1）写入评价。
        Activity activity = activityMapper.selectByIdForUpdate(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        // 3. 学生身份（加锁之后再读，保证一致性读快照不早于并发报名变更的提交）
        StudentVO student = studentMapper.selectByUserId(userId);
        if (student == null) {
            throw new BusinessException("学生信息不存在");
        }
        // 4. 报名：必须存在且有效（status=1）
        Registration registration = registrationMapper.selectByActivityAndStudent(activityId, student.getId());
        if (registration == null) {
            throw new BusinessException("您未报名该活动");
        }
        if (registration.getStatus() == null || registration.getStatus() != REGISTRATION_REGISTERED) {
            throw new BusinessException("当前报名状态无效，无法评价");
        }
        // 5. 活动未取消、未归档
        if (activity.getStatus() != null && activity.getStatus() == ActivityStatus.CANCELLED) {
            throw new BusinessException("活动已取消，无法评价");
        }
        if (activity.getStatus() != null && activity.getStatus() == ActivityStatus.ARCHIVED) {
            throw new BusinessException("活动已归档，无法评价");
        }
        // 6. 活动已到结束时间（now >= end_time；状态机未引入 ENDED，用时间判定）
        LocalDateTime endTime = activity.getEndTime();
        if (endTime == null) {
            throw new BusinessException("活动结束时间未设置，无法评价");
        }
        if (!Integer.valueOf(ActivityStatus.ENDED).equals(activity.getStatus()) || LocalDateTime.now().isBefore(endTime)) {
            throw new BusinessException("活动尚未结束，无法评价");
        }
        // 7. 签到：必须已完成签到（E-12 无签到不能评价）
        var attendance=attendanceMapper.selectByRegistrationId(registration.getId());
        if (attendance==null) throw new BusinessException("尚未完成活动签到，无法评价");
        if (!com.xingong.activitymanage.activity.service.AttendanceSessionService.effective(activity,true,true,attendance.checkoutTime!=null)) {
            throw new BusinessException("本活动需要完成签退后才能评价");
        }
        // 8. 是否已评价（唯一约束兜底，Service 层提前判断）
        if (evaluationMapper.selectByRegistrationId(registration.getId()) != null) {
            throw new BusinessException("您已评价该活动");
        }
        // 9. 落库（rating/content 由 DTO 校验保证 1~5 / <=500）
        Evaluation evaluation = new Evaluation();
        evaluation.setRegistrationId(registration.getId());
        evaluation.setRating(dto.getRating());
        evaluation.setContent(dto.getContent());
        evaluationMapper.insert(evaluation);
    }

    @Override
    public MyEvaluationVO getMy(Long activityId) {
        StudentVO student = requireCurrentStudent();
        Registration registration = registrationMapper.selectByActivityAndStudent(activityId, student.getId());
        MyEvaluationVO vo = new MyEvaluationVO();
        vo.setActivityId(activityId);
        vo.restriction="当前报名状态无效";
        if (registration == null) {
            return vo;
        }
        var a=requireActivityExists(activityId);
        var att=attendanceMapper.selectByRegistrationId(registration.getId());
        if (Integer.valueOf(1).equals(registration.getStatus())) {
            vo.restriction=switch(a.getStatus()) {
                case 5 -> "活动已取消";
                case 6 -> "活动已归档";
                case 4 -> a.getEndTime()==null || LocalDateTime.now().isBefore(a.getEndTime())?"活动尚未结束":
                    att==null?"尚未完成活动签到":
                    com.xingong.activitymanage.activity.service.AttendanceSessionService.effective(a,true,true,att.checkoutTime!=null)?null:"本活动需要完成签退后才能评价";
                default -> "活动尚未结束";
            };
        }
        Evaluation evaluation = evaluationMapper.selectByRegistrationId(registration.getId());
        if (evaluation != null) {
            vo.setRating(evaluation.getRating());
            vo.setContent(evaluation.getContent());
            vo.setCreateTime(evaluation.getCreateTime());
        }
        return vo;
    }

    @Override
    public PageResult<EvaluationVO> page(EvaluationQuery query) {
        Activity activity = requireActivityExists(query.getActivityId());
        if (!organizations.isOrganizationAdmin(activity)
                && !organizations.isAuthorizedOwner(activity)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动评价");
        }
        List<EvaluationVO> list = evaluationMapper.selectEvaluationList(query.getActivityId(),
                query.getOffset(), query.getPageSize());
        long total = evaluationMapper.countEvaluation(query.getActivityId());
        return PageResult.of(list, total);
    }

    @Override
    public EvaluationStatsVO stats(Long activityId) {
        Activity activity = requireActivityExists(activityId);
        if (!organizations.isOrganizationAdmin(activity)
                && !organizations.isAuthorizedOwner(activity)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动评价");
        }

        List<EvaluationRatingCountVO> rows = evaluationMapper.selectRatingDistribution(activityId);
        long[] counts = new long[6];
        long total = 0;
        long weightedSum = 0;
        if (rows != null) {
            for (EvaluationRatingCountVO row : rows) {
                if (row.getRating() == null || row.getRating() < 1 || row.getRating() > 5
                        || row.getCount() == null) {
                    continue;
                }
                counts[row.getRating()] = row.getCount();
                total += row.getCount();
                weightedSum += (long) row.getRating() * row.getCount();
            }
        }

        List<EvaluationRatingCountVO> distribution = new ArrayList<>(5);
        for (int rating = 1; rating <= 5; rating++) {
            EvaluationRatingCountVO item = new EvaluationRatingCountVO();
            item.setRating(rating);
            item.setCount(counts[rating]);
            distribution.add(item);
        }

        EvaluationStatsVO vo = new EvaluationStatsVO();
        vo.setTotal(total);
        // 未评价用户不进入分母；无评价时平均分为 null，不用 0 分代替
        vo.setAverageRating(total == 0 ? null
                : BigDecimal.valueOf(weightedSum)
                        .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP));
        vo.setDistribution(distribution);
        return vo;
    }

    @Override
    public PageResult<EvaluationVO> pageByStudent(Long studentId, PageQuery query) {
        if (studentId == null || studentMapper.selectById(studentId) == null) {
            throw new BusinessException("学生不存在");
        }
        PageQuery page = query == null ? new PageQuery() : query;
        List<EvaluationVO> list = evaluationMapper.selectEvaluationListByStudent(
                studentId, page.getOffset(), page.getPageSize());
        long total = evaluationMapper.countEvaluationByStudent(studentId);
        return PageResult.of(list, total);
    }

    // ---------- 内部工具 ----------

    private Activity requireActivityExists(Long activityId) {
        Activity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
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
