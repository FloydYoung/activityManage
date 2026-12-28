package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.dto.ActivityAuditDTO;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.dto.ActivityConditionDTO;
import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.dto.ActivityKeyChangeDTO;
import com.xingong.activitymanage.activity.dto.ActivityPostponeDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
import com.xingong.activitymanage.activity.vo.ActivityChangeVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionOptionVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionVO;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
import com.xingong.activitymanage.activity.vo.ActivityStatsVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.common.result.PageResult;

import java.util.List;

/**
 * 活动服务
 */
public interface ActivityService {

    Long create(ActivityCreateDTO dto);
    Long createApproved(ActivityCreateDTO dto, Long applicationId, int revision);
    void publish(Long id);

    void update(Long id, ActivityUpdateDTO dto);

    void delete(Long id);

    /**
     * 仅更新活动兴趣标签关联，用于存量活动补全。
     * 不修改活动字段、状态、报名/签到/评价/成果数据，不发送通知。
     */
    void updateInterestTags(Long id, List<Long> interestTagIds);

    PageResult<ActivityVO> page(ActivityQuery query);

    /** 导出当前用户可见范围内、符合筛选条件的全部活动（不分页） */
    List<ActivityVO> listForExport(ActivityQuery query);

    ActivityDetailVO getDetail(Long id);

    ActivityConditionVO getConditions(Long id);

    /** 条件配置页字典选项（专业/年级/班级/技能标签），供非 ADMIN 的负责人使用 */
    ActivityConditionOptionVO getConditionOptions();

    void saveConditions(Long id, ActivityConditionDTO dto);

    void submit(Long id);

    void audit(Long id, ActivityAuditDTO dto);

    void cancel(Long id, ActivityCancelDTO dto);

    /**
     * 活动延期：保存变更前后时间与原因，重新检查有效报名学生的真实课程/活动冲突，
     * 冲突者自动取消、其余转为待确认，并发送站内通知。
     */
    void postpone(Long id, ActivityPostponeDTO dto);

    /**
     * 关键信息变更：地点/时间/报名截止/人数/报名条件。
     * 变更前评估影响，禁止造成名额溢出或已报名学生资格/时间失效；记录字段级历史并通知受影响学生。
     */
    void changeKeyInfo(Long id, ActivityKeyChangeDTO dto);

    /** 归档：已结束/已取消活动进入只读归档态 */
    void archive(Long id);

    /** 当前用户可见范围内的活动状态统计 */
    ActivityStatsVO stats();

    /** 活动变更历史（管理员/活动负责人） */
    List<ActivityChangeVO> changes(Long id);
}
