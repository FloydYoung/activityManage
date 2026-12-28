package com.xingong.activitymanage.system.vo;

import com.xingong.activitymanage.activity.vo.EvaluationVO;
import com.xingong.activitymanage.activity.vo.StudentActivityVO;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.student.vo.GrowthProfileVO;
import com.xingong.activitymanage.student.vo.StudentTagVO;

/**
 * 学生综合档案（管理员只读视图）。
 *
 * <p>活动与评价默认返回第一页；后续分页/筛选使用独立接口，避免一次拉取全部记录。</p>
 */
public class StudentArchiveVO {

    private StudentBasicVO basic;
    private StudentAccountVO account;
    private StudentTagVO tags;
    private StudentScheduleVO schedule;
    private GrowthProfileVO growth;
    private PageResult<StudentActivityVO> activities;
    private PageResult<EvaluationVO> evaluations;

    public StudentBasicVO getBasic() {
        return basic;
    }

    public void setBasic(StudentBasicVO basic) {
        this.basic = basic;
    }

    public StudentAccountVO getAccount() {
        return account;
    }

    public void setAccount(StudentAccountVO account) {
        this.account = account;
    }

    public StudentTagVO getTags() {
        return tags;
    }

    public void setTags(StudentTagVO tags) {
        this.tags = tags;
    }

    public StudentScheduleVO getSchedule() {
        return schedule;
    }

    public void setSchedule(StudentScheduleVO schedule) {
        this.schedule = schedule;
    }

    public GrowthProfileVO getGrowth() {
        return growth;
    }

    public void setGrowth(GrowthProfileVO growth) {
        this.growth = growth;
    }

    public PageResult<StudentActivityVO> getActivities() {
        return activities;
    }

    public void setActivities(PageResult<StudentActivityVO> activities) {
        this.activities = activities;
    }

    public PageResult<EvaluationVO> getEvaluations() {
        return evaluations;
    }

    public void setEvaluations(PageResult<EvaluationVO> evaluations) {
        this.evaluations = evaluations;
    }
}
