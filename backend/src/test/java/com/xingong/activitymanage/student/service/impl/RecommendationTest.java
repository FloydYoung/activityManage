package com.xingong.activitymanage.student.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.student.constant.RecommendationScore;
import com.xingong.activitymanage.student.controller.RecommendationController;
import com.xingong.activitymanage.student.service.RecommendationService;
import com.xingong.activitymanage.student.vo.RecommendationVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 个性化推荐测试（Phase 13-4）。
 *
 * <p>断言均针对本用例自建的夹具活动ID，不依赖库内既有活动数量；凡有对照活动的一律用
 * 「两份夹具的分差」验证某条评分规则，避免受环境数据影响。</p>
 */
@SpringBootTest
class RecommendationTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 班级 3 = 计科2301 → 2023级(grade 3) → 计算机科学与技术(major 5) */
    private static final long CLASS_ID = 3L;
    private static final long MY_MAJOR_ID = 5L;
    private static final long MY_GRADE_ID = 3L;
    private static final long OTHER_MAJOR_ID = 6L;
    private static final long OTHER_GRADE_ID = 5L;
    /** 类型：1=学术讲座 2=文体活动 5=其他 */
    private static final long TYPE_LECTURE = 1L;
    private static final long TYPE_OTHER = 5L;

    @Autowired
    private RecommendationService recommendationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> tagIds = new ArrayList<>();
    private final List<Long> courseIds = new ArrayList<>();
    private final List<Long> fileIds = new ArrayList<>();
    private final List<Long> importIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p13rec" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P13推荐测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,?)",
                userId, "P13R" + s, CLASS_ID);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long tagId(int tagType, int offset) {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT id FROM tag WHERE tag_type=? ORDER BY id", Long.class, tagType);
        return ids.get(offset);
    }

    /** 公共有效兴趣标签（status=1, review_status=1） */
    private long publicInterestTagId(int offset) {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT id FROM tag WHERE tag_type=1 AND status=1 AND review_status=1 ORDER BY id",
                Long.class);
        return ids.get(offset);
    }

    private String tagName(long tagId) {
        return jdbcTemplate.queryForObject("SELECT tag_name FROM tag WHERE id=?", String.class, tagId);
    }

    /** 测试专用标签，可指定审核/启用状态，用例结束后删除 */
    private long createTag(String name, int tagType, int status, int reviewStatus) {
        jdbcTemplate.update(
                "INSERT INTO tag(tag_name, tag_type, category_id, status, review_status) VALUES(?,?,?,?,?)",
                name, tagType, tagType == 1 ? 1L : 10L, status, reviewStatus);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM tag WHERE tag_name=? AND tag_type=?",
                Long.class, name, tagType);
        tagIds.add(id);
        return id;
    }

    private void addActivityInterestTag(long activityId, long tagId) {
        jdbcTemplate.update("INSERT INTO activity_interest_tag(activity_id, tag_id) VALUES(?,?)",
                activityId, tagId);
    }

    /** 默认夹具：状态 2(已发布)、报名时间窗开启、开始时间在 3 天后 */
    private long createActivity(long creatorId, long typeId, String name) {
        return createActivity(creatorId, typeId, name, 2,
                LocalDateTime.now().plusDays(3).withHour(9).withMinute(0).withSecond(0).withNano(0),
                LocalDateTime.now().plusDays(3).withHour(11).withMinute(0).withSecond(0).withNano(0));
    }

    /**
     * 报名时间窗按 chk_signup_time（signup_end_time <= start_time）推导：
     * 未来活动开窗中、已过去的活动则窗口已关闭。
     */
    private long createActivity(long creatorId, long typeId, String name, int status,
                                LocalDateTime start, LocalDateTime end) {
        int s = SEQ.incrementAndGet();
        String activityName = name + s;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime signupEnd = start.minusMinutes(1).isBefore(now.plusDays(1))
                ? start.minusMinutes(1) : now.plusDays(1);
        LocalDateTime signupStart = now.minusDays(1).isBefore(signupEnd.minusDays(1))
                ? now.minusDays(1) : signupEnd.minusDays(1);
        String signupStartText = signupStart.format(FMT);
        String signupEndText = signupEnd.format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,?,'测试简介','慈溪校区',?,?,?,?,100,?,?)",
                activityName, typeId, start.format(FMT), end.format(FMT), signupStartText, signupEndText, status,
                creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class,
                activityName);
        activityIds.add(aid);
        return aid;
    }

    private void addMajorCondition(long activityId, long majorId) {
        jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, major_id) VALUES(?,?)",
                activityId, majorId);
    }

    private void addGradeCondition(long activityId, long gradeId) {
        jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, grade_id) VALUES(?,?)",
                activityId, gradeId);
    }

    private void addSkillCondition(long activityId, long tagId) {
        jdbcTemplate.update("INSERT INTO activity_requirement(activity_id, tag_id) VALUES(?,?)",
                activityId, tagId);
    }

    private void addTag(long studentId, long tagId) {
        jdbcTemplate.update("INSERT INTO student_tag(student_id, tag_id) VALUES(?,?)", studentId, tagId);
    }

    private long createRegistration(long activityId, long studentId) {
        jdbcTemplate.update("INSERT INTO registration(activity_id, student_id, status) VALUES(?,?,1)",
                activityId, studentId);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM registration WHERE activity_id=? AND student_id=?", Long.class, activityId, studentId);
    }

    /** 造一条与该活动开始时间同一天、覆盖第 1-4 节的课程，用于制造时间冲突 */
    private void addConflictingCourse(long studentId, long uploaderId, LocalDateTime activityStart) {
        int weekday = activityStart.getDayOfWeek().getValue();
        jdbcTemplate.update("INSERT INTO sys_file(original_name, storage_name, storage_path, file_size, uploader_id) "
                + "VALUES('t.xls','t.xls','upload/t.xls',1,?)", uploaderId);
        Long fileId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM sys_file", Long.class);
        fileIds.add(fileId);
        jdbcTemplate.update("INSERT INTO schedule_import(student_id, file_id, import_status, total_count, "
                + "success_count, fail_count) VALUES(?,?,1,1,1,0)", studentId, fileId);
        Long importId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM schedule_import", Long.class);
        importIds.add(importId);
        jdbcTemplate.update("INSERT INTO schedule_course(import_id, course_name, weekday, "
                + "start_section, end_section, start_week, end_week, week_type) VALUES(?,'冲突课程',?,1,4,1,100,0)",
                importId, weekday);
        courseIds.add(jdbcTemplate.queryForObject("SELECT MAX(id) FROM schedule_course", Long.class));
    }

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p13rec");
        loginUser.setRoles(List.of("STUDENT"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    /** 一次取全量结果的查询（pageSize 上限 100），避免分页把夹具挤出当前页 */
    private PageResult<RecommendationVO> recommendAll() {
        PageQuery query = new PageQuery();
        query.setPageNum(1);
        query.setPageSize(100);
        return recommendationService.recommend(query);
    }

    private RecommendationVO find(PageResult<RecommendationVO> page, long activityId) {
        for (RecommendationVO vo : page.getRows()) {
            if (vo.getActivityId() == activityId) {
                return vo;
            }
        }
        return null;
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='GRADE' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='CLASS' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_interest_tag WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM registration WHERE activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long tagId : tagIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE tag_id=?", tagId);
            jdbcTemplate.update("DELETE FROM activity_interest_tag WHERE tag_id=?", tagId);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE tag_id=?", tagId);
            jdbcTemplate.update("DELETE FROM tag WHERE id=?", tagId);
        }
        for (long cid : courseIds) {
            jdbcTemplate.update("DELETE FROM schedule_course WHERE id=?", cid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM schedule_course WHERE import_id IN (SELECT id FROM schedule_import WHERE student_id=?)", sid);
            jdbcTemplate.update("DELETE FROM schedule_import WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long fid : fileIds) {
            jdbcTemplate.update("DELETE FROM sys_file WHERE id=?", fid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        tagIds.clear();
        courseIds.clear();
        studentIds.clear();
        userIds.clear();
        fileIds.clear();
        importIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 1. 兴趣匹配 ----------

    @Test
    void 兴趣匹配增加评分() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        long interestId = publicInterestTagId(0);
        addTag(studentId, interestId);

        long matched = createActivity(creatorId, TYPE_OTHER, "P13推荐-兴趣关联活动");
        addActivityInterestTag(matched, interestId);
        long baseline = createActivity(creatorId, TYPE_OTHER, "P13推荐-兴趣对照活动");

        setAuth(userId);
        PageResult<RecommendationVO> page = recommendAll();

        RecommendationVO hit = find(page, matched);
        RecommendationVO miss = find(page, baseline);
        assertNotNull(hit, "命中兴趣标签的活动应被推荐");
        assertNotNull(miss, "无匹配的活动也应进入候选（无条件限制）");
        assertEquals(RecommendationScore.INTEREST_MATCH_SCORE, hit.getScore() - miss.getScore());
        assertEquals(100, hit.getInterestMatchScore());
        assertEquals(List.of(tagName(interestId)), hit.getMatchedInterestTags());
        assertTrue(hit.getInterestMatchReason().contains("1项兴趣标签"));
        assertTrue(hit.getReasons().stream().anyMatch(r -> r.contains("兴趣标签")),
                "应给出可读的兴趣匹配理由：" + hit.getReasons());
        assertEquals(0, miss.getInterestMatchScore());
        assertTrue(miss.getMatchedInterestTags().isEmpty());
        assertNull(miss.getInterestMatchReason());
    }

    @Test
    void 兴趣匹配度_部分匹配按Jaccard计算() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        long tagA = publicInterestTagId(0);
        long tagB = publicInterestTagId(1);
        long tagC = publicInterestTagId(2);
        addTag(studentId, tagA);
        addTag(studentId, tagB);

        long activityId = createActivity(creatorId, TYPE_OTHER, "P13推荐-部分兴趣活动");
        addActivityInterestTag(activityId, tagA);
        addActivityInterestTag(activityId, tagC);

        setAuth(userId);
        RecommendationVO vo = find(recommendAll(), activityId);

        assertNotNull(vo);
        // 交集 1 / 并集 3 = 33.33% -> 33
        assertEquals(33, vo.getInterestMatchScore());
        assertEquals(List.of(tagName(tagA)), vo.getMatchedInterestTags());
        assertEquals("与你的1项兴趣标签相匹配", vo.getInterestMatchReason());
        // 33% × 40 = 13.2 -> 13
        assertEquals(13, vo.getScore());
    }

    @Test
    void 兴趣无匹配或任一侧为空_不产生虚假匹配度() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        long studentTag = publicInterestTagId(0);
        long otherTag = publicInterestTagId(1);
        addTag(studentId, studentTag);

        long noMatch = createActivity(creatorId, TYPE_OTHER, "P13推荐-兴趣不匹配");
        addActivityInterestTag(noMatch, otherTag);
        long activityNoTags = createActivity(creatorId, TYPE_OTHER, "P13推荐-活动无兴趣标签");

        setAuth(userId);
        PageResult<RecommendationVO> page = recommendAll();
        RecommendationVO noMatchVo = find(page, noMatch);
        RecommendationVO noTagsVo = find(page, activityNoTags);
        assertNotNull(noMatchVo);
        assertNotNull(noTagsVo);
        assertEquals(0, noMatchVo.getInterestMatchScore());
        assertEquals(0, noTagsVo.getInterestMatchScore());
        assertTrue(noMatchVo.getMatchedInterestTags().isEmpty());
        assertTrue(noTagsVo.getMatchedInterestTags().isEmpty());

        // 学生没有任何兴趣标签时，原有推荐结果仍然返回
        long userNoTags = createUser();
        createStudent(userNoTags);
        setAuth(userNoTags);
        RecommendationVO noStudentTagsVo = find(recommendAll(), noMatch);
        assertNotNull(noStudentTagsVo, "学生无兴趣标签时活动不能消失");
        assertEquals(0, noStudentTagsVo.getInterestMatchScore());
    }

    @Test
    void 待审核和停用兴趣标签不参与匹配() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        String suffix = String.valueOf(SEQ.incrementAndGet());
        long pending = createTag("P13待审核兴趣" + suffix, TagType.INTEREST, 0, 0);
        long rejected = createTag("P13驳回兴趣" + suffix, TagType.INTEREST, 0, 2);
        addTag(studentId, pending);
        addTag(studentId, rejected);
        long activityId = createActivity(creatorId, TYPE_OTHER, "P13推荐-非公共兴趣活动");
        addActivityInterestTag(activityId, pending);
        addActivityInterestTag(activityId, rejected);

        setAuth(userId);
        RecommendationVO vo = find(recommendAll(), activityId);

        assertNotNull(vo);
        assertEquals(0, vo.getInterestMatchScore());
        assertTrue(vo.getMatchedInterestTags().isEmpty());
    }

    @Test
    void 技能标签不参与兴趣匹配() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        long skillId = tagId(TagType.SKILL, 0);
        addTag(studentId, skillId);
        long activityId = createActivity(creatorId, TYPE_OTHER, "P13推荐-技能非兴趣");
        // 即使数据异常地建立了活动兴趣关联，推荐查询也会按 tag_type=1 过滤
        addActivityInterestTag(activityId, skillId);

        setAuth(userId);
        RecommendationVO vo = find(recommendAll(), activityId);

        assertNotNull(vo);
        assertEquals(0, vo.getInterestMatchScore());
        assertTrue(vo.getMatchedInterestTags().isEmpty());
    }

    @Test
    void 兴趣集合重复数据按去重后计算() {
        // 两侧都含重复元素，结果应与去重后的集合完全一致
        assertEquals(33, RecommendationServiceImpl.jaccardScore(
                List.of(1L, 1L, 2L, 2L), List.of(2L, 2L, 3L, 3L)));
        assertEquals(RecommendationServiceImpl.jaccardScore(List.of(1L, 2L), List.of(2L, 3L)),
                RecommendationServiceImpl.jaccardScore(
                        List.of(1L, 1L, 2L), List.of(2L, 2L, 3L)));
        assertEquals(100, RecommendationServiceImpl.jaccardScore(
                List.of(1L, 1L), List.of(1L, 1L)));
        assertEquals(0, RecommendationServiceImpl.jaccardScore(List.of(), List.of(1L)));
        assertEquals(0, RecommendationServiceImpl.jaccardScore(List.of(1L), List.of()));
    }

    @Test
    void 高兴趣匹配度活动优先展示() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        long interestId = publicInterestTagId(0);
        addTag(studentId, interestId);

        LocalDateTime start = LocalDateTime.now().plusDays(4).withHour(9).withMinute(0)
                .withSecond(0).withNano(0);
        long matched = createActivity(creatorId, TYPE_OTHER, "P13推荐-高匹配排序", 2,
                start, start.plusHours(1));
        addActivityInterestTag(matched, interestId);
        long baseline = createActivity(creatorId, TYPE_OTHER, "P13推荐-低匹配排序", 2,
                start.plusHours(2), start.plusHours(3));

        setAuth(userId);
        List<RecommendationVO> rows = recommendAll().getRows();
        int matchedIndex = indexOf(rows, matched);
        int baselineIndex = indexOf(rows, baseline);
        assertTrue(matchedIndex >= 0 && baselineIndex >= 0);
        assertTrue(matchedIndex < baselineIndex, "高兴趣匹配活动应排在无匹配活动之前");
    }

    @Test
    void 匹配度相同沿用原有开始时间排序() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        long interestId = publicInterestTagId(0);
        addTag(studentId, interestId);

        LocalDateTime base = LocalDateTime.now().plusDays(5).withHour(9).withMinute(0)
                .withSecond(0).withNano(0);
        long earlier = createActivity(creatorId, TYPE_OTHER, "P13推荐-同匹配早开始", 2,
                base, base.plusHours(1));
        addActivityInterestTag(earlier, interestId);
        long later = createActivity(creatorId, TYPE_OTHER, "P13推荐-同匹配晚开始", 2,
                base.plusDays(1), base.plusDays(1).plusHours(1));
        addActivityInterestTag(later, interestId);

        setAuth(userId);
        List<RecommendationVO> rows = recommendAll().getRows();
        assertTrue(indexOf(rows, earlier) < indexOf(rows, later),
                "匹配度相同时应沿用原有开始时间升序");
    }

    @Test
    void 兴趣推荐只使用当前学生自己的标签() {
        long creatorId = createUser();
        long userA = createUser();
        long studentA = createStudent(userA);
        long userB = createUser();
        createStudent(userB);
        long interestId = publicInterestTagId(0);
        addTag(studentA, interestId);

        long activityId = createActivity(creatorId, TYPE_OTHER, "P13推荐-兴趣隔离");
        addActivityInterestTag(activityId, interestId);

        setAuth(userA);
        RecommendationVO matchA = find(recommendAll(), activityId);
        assertNotNull(matchA);
        assertEquals(100, matchA.getInterestMatchScore());

        setAuth(userB);
        RecommendationVO matchB = find(recommendAll(), activityId);
        assertNotNull(matchB, "无兴趣标签的学生仍应看到活动");
        assertEquals(0, matchB.getInterestMatchScore());
        assertTrue(matchB.getMatchedInterestTags().isEmpty());
    }

    private int indexOf(List<RecommendationVO> rows, long activityId) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).getActivityId() == activityId) {
                return i;
            }
        }
        return -1;
    }

    // ---------- 2. 技能匹配 ----------

    @Test
    void 技能匹配增加评分() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        long skillId = tagId(TagType.SKILL, 0); // 「编程」
        addTag(studentId, skillId);

        long matched = createActivity(creatorId, TYPE_OTHER, "P13推荐-技能匹配活动");
        addSkillCondition(matched, skillId);
        long baseline = createActivity(creatorId, TYPE_OTHER, "P13推荐-技能对照活动");

        setAuth(userId);
        PageResult<RecommendationVO> page = recommendAll();

        RecommendationVO hit = find(page, matched);
        RecommendationVO miss = find(page, baseline);
        assertNotNull(hit, "满足技能条件的活动应被推荐");
        assertEquals(RecommendationScore.SKILL_MATCH_SCORE, hit.getScore() - miss.getScore());
        assertTrue(hit.getReasons().stream().anyMatch(r -> r.contains("技能标签")),
                "应给出可读的技能匹配理由：" + hit.getReasons());
    }

    // ---------- 3. 专业匹配 ----------

    @Test
    void 专业匹配增加评分() {
        long creatorId = createUser();
        long userId = createUser();
        createStudent(userId);

        long matched = createActivity(creatorId, TYPE_OTHER, "P13推荐-专业匹配活动");
        addMajorCondition(matched, MY_MAJOR_ID);
        long baseline = createActivity(creatorId, TYPE_OTHER, "P13推荐-专业对照活动");

        setAuth(userId);
        PageResult<RecommendationVO> page = recommendAll();

        RecommendationVO hit = find(page, matched);
        RecommendationVO miss = find(page, baseline);
        assertNotNull(hit);
        assertEquals(RecommendationScore.MAJOR_MATCH_SCORE, hit.getScore() - miss.getScore());
        assertTrue(hit.getReasons().stream().anyMatch(r -> r.contains("专业")),
                "应给出可读的专业匹配理由：" + hit.getReasons());
    }

    // ---------- 4. 年级匹配 ----------

    @Test
    void 年级匹配增加评分() {
        long creatorId = createUser();
        long userId = createUser();
        createStudent(userId);

        long matched = createActivity(creatorId, TYPE_OTHER, "P13推荐-年级匹配活动");
        addGradeCondition(matched, MY_GRADE_ID);
        long baseline = createActivity(creatorId, TYPE_OTHER, "P13推荐-年级对照活动");

        setAuth(userId);
        PageResult<RecommendationVO> page = recommendAll();

        RecommendationVO hit = find(page, matched);
        RecommendationVO miss = find(page, baseline);
        assertNotNull(hit);
        assertEquals(RecommendationScore.GRADE_MATCH_SCORE, hit.getScore() - miss.getScore());
        assertTrue(hit.getReasons().stream().anyMatch(r -> r.contains("年级")),
                "应给出可读的年级匹配理由：" + hit.getReasons());
    }

    // ---------- 5. 历史活动类型偏好 ----------

    @Test
    void 历史活动类型偏好增加评分() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        // 一条已结束(type=1)的历史活动
        long finished = createActivity(creatorId, TYPE_LECTURE, "P13推荐-历史活动", 4,
                LocalDateTime.now().minusDays(10), LocalDateTime.now().minusDays(9));
        createRegistration(finished, studentId);

        long sameType = createActivity(creatorId, TYPE_LECTURE, "P13推荐-同类型候选");
        long otherType = createActivity(creatorId, TYPE_OTHER, "P13推荐-异类型候选");

        setAuth(userId);
        PageResult<RecommendationVO> page = recommendAll();

        RecommendationVO hit = find(page, sameType);
        RecommendationVO miss = find(page, otherType);
        assertNotNull(hit);
        assertEquals(RecommendationScore.HISTORY_TYPE_SCORE, hit.getScore() - miss.getScore());
        assertTrue(hit.getReasons().stream().anyMatch(r -> r.contains("你曾参加过")),
                "应给出可读的历史偏好理由：" + hit.getReasons());
    }

    // ---------- 6. 已报名活动被排除 ----------

    @Test
    void 已报名活动被排除() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);
        long activityId = createActivity(creatorId, TYPE_OTHER, "P13推荐-已报名活动");

        setAuth(userId);
        assertNotNull(find(recommendAll(), activityId), "报名前应出现在推荐中");

        createRegistration(activityId, studentId);
        assertNull(find(recommendAll(), activityId), "已有效报名的活动不应再被推荐");
    }

    // ---------- 7. 课表冲突活动被排除 ----------

    @Test
    void 课表冲突活动被排除() {
        long creatorId = createUser();
        long userId = createUser();
        long studentId = createStudent(userId);

        LocalDateTime start = LocalDateTime.now().plusDays(3).withHour(9).withMinute(0)
                .withSecond(0).withNano(0);
        long conflicting = createActivity(creatorId, TYPE_OTHER, "P13推荐-课表冲突活动", 2,
                start, start.plusHours(2));
        // 换一天，避开与课程同星期，作为「不受影响」的对照
        long normal = createActivity(creatorId, TYPE_OTHER, "P13推荐-无冲突活动", 2,
                start.plusDays(1), start.plusDays(1).plusHours(2));

        addConflictingCourse(studentId, userId, start);

        setAuth(userId);
        PageResult<RecommendationVO> page = recommendAll();

        assertNull(find(page, conflicting), "与课表冲突的活动不应被推荐");
        assertNotNull(find(page, normal), "其余活动不受影响");
    }

    // ---------- 8/9/10. 不满足条件的活动被排除 ----------

    @Test
    void 不满足技能条件被排除() {
        long creatorId = createUser();
        long userId = createUser();
        createStudent(userId);
        long activityId = createActivity(creatorId, TYPE_OTHER, "P13推荐-技能不足活动");
        addSkillCondition(activityId, tagId(TagType.SKILL, 1)); // 学生不具备该技能

        setAuth(userId);
        assertNull(find(recommendAll(), activityId));
    }

    @Test
    void 不满足专业条件被排除() {
        long creatorId = createUser();
        long userId = createUser();
        createStudent(userId);
        long activityId = createActivity(creatorId, TYPE_OTHER, "P13推荐-专业不符活动");
        addMajorCondition(activityId, OTHER_MAJOR_ID);

        setAuth(userId);
        assertNull(find(recommendAll(), activityId));
    }

    @Test
    void 不满足年级条件被排除() {
        long creatorId = createUser();
        long userId = createUser();
        createStudent(userId);
        long activityId = createActivity(creatorId, TYPE_OTHER, "P13推荐-年级不符活动");
        addGradeCondition(activityId, OTHER_GRADE_ID);

        setAuth(userId);
        assertNull(find(recommendAll(), activityId));
    }

    // ---------- 11. 已结束活动被排除 ----------

    @Test
    void 已结束活动被排除() {
        long creatorId = createUser();
        long userId = createUser();
        createStudent(userId);
        // 状态已是已结束(4)
        long ended = createActivity(creatorId, TYPE_OTHER, "P13推荐-已结束活动", 4,
                LocalDateTime.now().minusDays(5), LocalDateTime.now().minusDays(4));
        // 状态仍为已发布(2)，但结束时间已过（状态机未及时翻转的兜底场景）
        long expired = createActivity(creatorId, TYPE_OTHER, "P13推荐-已过期活动", 2,
                LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(2));

        setAuth(userId);
        PageResult<RecommendationVO> page = recommendAll();

        assertNull(find(page, ended), "已结束活动不应被推荐");
        assertNull(find(page, expired), "结束时间已过的活动不应被推荐");
    }

    // ---------- 12. 已取消活动被排除 ----------

    @Test
    void 已取消活动被排除() {
        long creatorId = createUser();
        long userId = createUser();
        createStudent(userId);
        long cancelled = createActivity(creatorId, TYPE_OTHER, "P13推荐-已取消活动", 5,
                LocalDateTime.now().plusDays(3), LocalDateTime.now().plusDays(3).plusHours(2));
        long draft = createActivity(creatorId, TYPE_OTHER, "P13推荐-草稿活动", 0,
                LocalDateTime.now().plusDays(3), LocalDateTime.now().plusDays(3).plusHours(2));
        long pending = createActivity(creatorId, TYPE_OTHER, "P13推荐-待审核活动", 1,
                LocalDateTime.now().plusDays(3), LocalDateTime.now().plusDays(3).plusHours(2));

        setAuth(userId);
        PageResult<RecommendationVO> page = recommendAll();

        assertNull(find(page, cancelled), "已取消活动不应被推荐");
        assertNull(find(page, draft), "草稿活动不应被推荐");
        assertNull(find(page, pending), "待审核活动不应被推荐");
    }

    // ---------- 13. 无条件活动正常进入候选 ----------

    @Test
    void 无条件活动正常进入候选() {
        long creatorId = createUser();
        long userId = createUser();
        createStudent(userId);
        long open = createActivity(creatorId, TYPE_OTHER, "P13推荐-无限制活动");

        setAuth(userId);
        RecommendationVO vo = find(recommendAll(), open);

        assertNotNull(vo, "未设置任何条件的活动应进入候选");
        assertEquals(0, vo.getScore());
        assertFalse(vo.getReasons().isEmpty(), "应给出兜底说明文案");
    }

    // ---------- 14. 无更多结果时返回空列表不报错 ----------

    @Test
    void 无更多结果时返回空列表不报错() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);

        PageQuery query = new PageQuery();
        query.setPageNum(9999);
        query.setPageSize(10);
        PageResult<RecommendationVO> page = recommendationService.recommend(query);

        assertNotNull(page);
        assertNotNull(page.getRows());
        assertTrue(page.getRows().isEmpty(), "越界页应返回空列表而不是抛异常");
    }

    // ---------- 15. STUDENT 只能看到自己的推荐 ----------

    @Test
    void 推荐基于本人标签_不串号() {
        long creatorId = createUser();
        long userA = createUser();
        long studentA = createStudent(userA);
        long userB = createUser();
        createStudent(userB);

        long skillId = tagId(TagType.SKILL, 0);
        addTag(studentA, skillId);
        long activityId = createActivity(creatorId, TYPE_OTHER, "P13推荐-技能专属活动");
        addSkillCondition(activityId, skillId);

        setAuth(userA);
        assertNotNull(find(recommendAll(), activityId), "A 具备该技能，应看到该活动");

        setAuth(userB);
        assertNull(find(recommendAll(), activityId), "B 不具备该技能，不应看到");
    }

    @Test
    void 推荐结果每条都带可读理由() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);

        for (RecommendationVO vo : recommendAll().getRows()) {
            assertNotNull(vo.getTitle());
            assertFalse(vo.getReasons().isEmpty(), "每条推荐都必须能解释为什么推荐");
            assertTrue(vo.getScore() >= 0);
        }
    }

    // ---------- 接口不接收 studentId ----------

    @Test
    void 推荐接口不接受前端传入的studentId() {
        Method method = Arrays.stream(RecommendationController.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("recommend"))
                .findFirst()
                .orElseThrow();
        assertEquals(1, method.getParameterCount(), "只应接收分页参数");
        assertEquals(PageQuery.class, method.getParameterTypes()[0]);
        assertFalse(Arrays.stream(method.getParameterTypes())
                        .anyMatch(t -> t.getSimpleName().toLowerCase().contains("student")),
                "接口参数中不得出现学生ID");
    }
}
