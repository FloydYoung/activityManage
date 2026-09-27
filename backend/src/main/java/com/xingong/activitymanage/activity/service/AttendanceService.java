package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.AttendanceQuery;
import com.xingong.activitymanage.activity.vo.AttendanceCandidateVO;
import com.xingong.activitymanage.activity.vo.AttendanceStatsVO;
import com.xingong.activitymanage.activity.vo.AttendanceVO;
import com.xingong.activitymanage.activity.vo.MyAttendanceVO;
import com.xingong.activitymanage.common.result.PageResult;

import java.util.List;

/**
 * 活动签到服务
 */
public interface AttendanceService {

    /** 代签到候选查询：按学号/姓名搜索本活动有效报名学生（管理员/负责人） */
    List<AttendanceCandidateVO> listCandidates(Long activityId, String keyword);

    /** 负责人代签到（按报名记录签到，操作人记为当前登录用户） */
    void manualSignIn(Long activityId, Long registrationId);

    /** 查询本人签到状态 */
    MyAttendanceVO getMy(Long activityId);

    /** 签到名单分页查询（管理员/负责人） */
    PageResult<AttendanceVO> page(AttendanceQuery query);

    /** 签到统计（报名人数/已签到/未签到） */
    AttendanceStatsVO stats(Long activityId);
}
