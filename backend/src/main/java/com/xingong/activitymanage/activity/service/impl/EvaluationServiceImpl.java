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
import com.xingong.activitymanage.activity.vo.EvaluationVO;
import com.xingong.activitymanage.activity.vo.MyEvaluationVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.mapper.StudentMapper;
import com.xingong.activitymanage.system.vo.StudentVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 活动评价服务实现
 */
@Service
public class EvaluationServiceImpl implements EvaluationService {

    private static final int REGISTRATION_REGISTERED = 1;

    private final EvaluationMapper evaluationMapper;
    private final ActivityMapper activityMapper;
    private final RegistrationMapper registrationMapper;
    private final AttendanceMapper attendanceMapper;
    private final StudentMapper studentMapper;

    public EvaluationServiceImpl(EvaluationMapper evaluationMapper,
                                 ActivityMapper activityMapper,
                                 RegistrationMapper registrationMapper,
                                 AttendanceMapper attendanceMapper,
                                 StudentMapper studentMapper) {
        this.evaluationMapper = evaluationMapper;
        this.activityMapper = activityMapper;
        this.registrationMapper = registrationMapper;
        this.attendanceMapper = attendanceMapper;
        this.studentMapper = studentMapper;
    }

    @Override
    @Transactional
    public void create(Long activityId, EvaluationCreateDTO dto) {
        // 1. 学生身份
        StudentVO student = requireCurrentStudent();
        // 2. 活动
        Activity activity = activityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        // 3. 报名：必须存在且有效（status=1）
        Registration registration = registrationMapper.selectByActivityAndStudent(activityId, student.getId());
        if (registration == null) {
            throw new BusinessException("您未报名该活动");
        }
        if (registration.getStatus() == null || registration.getStatus() != REGISTRATION_REGISTERED) {
            throw new BusinessException("报名已取消，无法评价");
        }
        // 4. 活动未取消
        if (activity.getStatus() != null && activity.getStatus() == ActivityStatus.CANCELLED) {
            throw new BusinessException("活动已取消，无法评价");
        }
        // 5. 活动已到结束时间（now >= end_time；状态机未引入 ENDED，用时间判定）
        LocalDateTime endTime = activity.getEndTime();
        if (endTime == null) {
            throw new BusinessException("活动结束时间未设置，无法评价");
        }
        if (LocalDateTime.now().isBefore(endTime)) {
            throw new BusinessException("活动尚未结束，无法评价");
        }
        // 6. 签到：必须已完成签到（E-12 无签到不能评价）
        if (attendanceMapper.selectByRegistrationId(registration.getId()) == null) {
            throw new BusinessException("您尚未签到，无法评价");
        }
        // 7. 是否已评价（唯一约束兜底，Service 层提前判断）
        if (evaluationMapper.selectByRegistrationId(registration.getId()) != null) {
            throw new BusinessException("您已评价该活动");
        }
        // 8. 落库（rating/content 由 DTO 校验保证 1~5 / <=500）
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
        if (registration == null) {
            return vo;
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
        if (!SecurityUtils.hasRole(Constants.ROLE_ADMIN)
                && !Objects.equals(activity.getCreatorId(), SecurityUtils.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权查看该活动评价");
        }
        List<EvaluationVO> list = evaluationMapper.selectEvaluationList(query.getActivityId(),
                query.getOffset(), query.getPageSize());
        long total = evaluationMapper.countEvaluation(query.getActivityId());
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
