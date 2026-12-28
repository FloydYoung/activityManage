package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.dto.CustomTagClassifyDTO;
import com.xingong.activitymanage.activity.dto.CustomTagSaveDTO;
import com.xingong.activitymanage.activity.dto.TagSaveDTO;
import com.xingong.activitymanage.activity.service.CustomTagService;
import com.xingong.activitymanage.activity.service.TagAdminService;
import com.xingong.activitymanage.activity.service.TagClassifyRateLimiter;
import com.xingong.activitymanage.activity.service.TagService;
import com.xingong.activitymanage.activity.vo.CustomTagClassifyVO;
import com.xingong.activitymanage.activity.vo.CustomTagSaveVO;
import com.xingong.activitymanage.ai.service.AiServiceClient;
import com.xingong.activitymanage.ai.vo.AiTagClassifyResultVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.student.dto.StudentTagUpdateDTO;
import com.xingong.activitymanage.student.service.StudentTagService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * 学生自定义标签：AI 分类校验、查重、待审核与关联本人。
 */
@SpringBootTest
class CustomTagTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private CustomTagService customTagService;

    @Autowired
    private TagAdminService tagAdminService;

    @Autowired
    private TagService tagService;

    @Autowired
    private StudentTagService studentTagService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private AiServiceClient aiServiceClient;

    @MockBean
    private TagClassifyRateLimiter rateLimiter;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> tagIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p18tag" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P18自定义标签测试");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        String no = "P18T" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, no);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private Long categoryId(int tagType) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM tag_category WHERE tag_type=? ORDER BY sort_order, id LIMIT 1",
                Long.class, tagType);
    }

    private Long fallbackCategoryId(int tagType) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM tag_category WHERE tag_type=? AND category_name=? LIMIT 1",
                Long.class, tagType, tagType == TagType.INTEREST ? "其他兴趣" : "其他技能");
    }

    private long createAdminTag(String name, int tagType) {
        TagSaveDTO dto = new TagSaveDTO();
        dto.setTagName(name);
        dto.setTagType(tagType);
        dto.setCategoryId(categoryId(tagType));
        dto.setSortOrder(0);
        dto.setStatus(1);
        Long id = tagAdminService.add(dto);
        tagIds.add(id);
        return id;
    }

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p18tag");
        loginUser.setRoles(List.of("STUDENT"));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private CustomTagSaveDTO saveDTO(String name, int tagType, Long categoryId) {
        CustomTagSaveDTO dto = new CustomTagSaveDTO();
        dto.setTagName(name);
        dto.setTagType(tagType);
        dto.setCategoryId(categoryId);
        dto.setDescription("测试标签说明");
        return dto;
    }

    private CustomTagClassifyDTO classifyDTO(String name, int tagType) {
        CustomTagClassifyDTO dto = new CustomTagClassifyDTO();
        dto.setTagName(name);
        dto.setTagType(tagType);
        dto.setDescription("测试说明");
        return dto;
    }

    private AiTagClassifyResultVO aiResult(int tagType, Long categoryId, double confidence) {
        AiTagClassifyResultVO result = new AiTagClassifyResultVO();
        result.setTagType(tagType);
        result.setCategoryId(categoryId);
        result.setConfidence(confidence);
        result.setReason("根据名称语义判断");
        return result;
    }

    @AfterEach
    void cleanup() {
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", sid);
        }
        for (long tagId : tagIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE tag_id=?", tagId);
            jdbcTemplate.update("DELETE FROM tag WHERE id=?", tagId);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        studentIds.clear();
        userIds.clear();
        tagIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 1. 完全同名：复用不新建 ----------

    @Test
    void 完全同名_复用现有标签并关联本人() {
        long userId = createUser();
        long studentId = createStudent(userId);
        String name = "同名标签" + SEQ.incrementAndGet();
        long existingId = createAdminTag(name, TagType.INTEREST);
        setAuth(userId);

        Long before = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tag WHERE tag_type=? AND tag_name=?", Long.class,
                TagType.INTEREST, name);
        CustomTagSaveVO vo = customTagService.save(saveDTO(name, TagType.INTEREST, categoryId(TagType.INTEREST)));
        Long after = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tag WHERE tag_type=? AND tag_name=?", Long.class,
                TagType.INTEREST, name);

        assertEquals("REUSED_EXISTING", vo.getResult());
        assertEquals(existingId, vo.getTagId());
        assertFalse(vo.isPending());
        assertEquals(before, after, "完全同名不得新建标签");
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag WHERE student_id=? AND tag_id=?",
                Long.class, studentId, existingId));
    }

    @Test
    void 兴趣与技能_同名标签互不复用() {
        long userId = createUser();
        long studentId = createStudent(userId);
        String name = "跨类型同名" + SEQ.incrementAndGet();
        long interestId = createAdminTag(name, TagType.INTEREST);
        long skillId = createAdminTag(name, TagType.SKILL);
        setAuth(userId);

        CustomTagSaveVO vo = customTagService.save(saveDTO(name, TagType.SKILL, categoryId(TagType.SKILL)));
        assertEquals("REUSED_EXISTING", vo.getResult());
        assertEquals(skillId, vo.getTagId());
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag WHERE student_id=? AND tag_id=?",
                Long.class, studentId, skillId));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag WHERE student_id=? AND tag_id=?",
                Long.class, studentId, interestId));
    }

    // ---------- 2. 相似标签：只提示，不自动合并 ----------

    @Test
    void 相似标签_未确认不创建_确认后创建待审核标签() {
        long userId = createUser();
        long studentId = createStudent(userId);
        String base = "摄影拓展" + SEQ.incrementAndGet();
        long baseId = createAdminTag(base, TagType.INTEREST);
        String similarName = base + "技巧";
        setAuth(userId);

        CustomTagSaveVO pending = customTagService.save(
                saveDTO(similarName, TagType.INTEREST, categoryId(TagType.INTEREST)));
        assertEquals("CONFIRM_REQUIRED", pending.getResult());
        assertEquals(baseId, pending.getSimilarTagId());
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag WHERE student_id=?", Long.class, studentId),
                "未确认相似提示时不得建立关联");

        CustomTagSaveDTO confirmed = saveDTO(similarName, TagType.INTEREST, categoryId(TagType.INTEREST));
        confirmed.setConfirmSimilar(true);
        CustomTagSaveVO created = customTagService.save(confirmed);

        assertEquals("CREATED_PENDING", created.getResult());
        assertTrue(created.isPending());
        assertTrue(created.isAssociated());
        assertNotNull(created.getTagId());
        tagIds.add(created.getTagId());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT status FROM tag WHERE id=?", Integer.class, created.getTagId()));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT review_status FROM tag WHERE id=?", Integer.class, created.getTagId()));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag WHERE student_id=? AND tag_id=?",
                Long.class, studentId, created.getTagId()));
        // 相似标签本身不被修改
        assertEquals(base, jdbcTemplate.queryForObject(
                "SELECT tag_name FROM tag WHERE id=?", String.class, baseId));
    }

    // ---------- 3. 待审核标签隔离 ----------

    @Test
    void 待审核标签_其他学生不可使用() {
        long userA = createUser();
        long studentA = createStudent(userA);
        long userB = createUser();
        createStudent(userB);
        String name = "待审核隔离" + SEQ.incrementAndGet();
        setAuth(userA);
        CustomTagSaveVO created = customTagService.save(
                saveDTO(name, TagType.INTEREST, categoryId(TagType.INTEREST)));
        assertEquals("CREATED_PENDING", created.getResult());
        tagIds.add(created.getTagId());

        // 其他学生同名提交：命中他人待审核标签，拒绝
        setAuth(userB);
        BusinessException ex = assertThrows(BusinessException.class, () -> customTagService.save(
                saveDTO(name, TagType.INTEREST, categoryId(TagType.INTEREST))));
        assertTrue(ex.getMessage().contains("审核中"));

        // 其他学生直接篡改标签ID提交本人标签：待审核标签不满足启用条件
        StudentTagUpdateDTO update = new StudentTagUpdateDTO();
        update.setInterestTagIds(List.of(created.getTagId()));
        assertThrows(BusinessException.class, () -> studentTagService.updateMyTags(update));

        // 创建者本人重复提交：返回仍在审核，不重复建标签
        setAuth(userA);
        CustomTagSaveVO again = customTagService.save(
                saveDTO(name, TagType.INTEREST, categoryId(TagType.INTEREST)));
        assertEquals("ALREADY_PENDING", again.getResult());
        assertEquals(created.getTagId(), again.getTagId());
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tag WHERE tag_type=? AND tag_name=?",
                Long.class, TagType.INTEREST, name));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag WHERE student_id=? AND tag_id=?",
                Long.class, studentA, created.getTagId()));
    }

    // ---------- 4. 管理员审核 ----------

    @Test
    void 管理员审核_通过后进入公共字典_驳回保留学生关联() {
        long userId = createUser();
        long studentId = createStudent(userId);
        String name = "审核流转" + SEQ.incrementAndGet();
        setAuth(userId);
        CustomTagSaveVO created = customTagService.save(
                saveDTO(name, TagType.INTEREST, categoryId(TagType.INTEREST)));
        Long tagId = created.getTagId();
        tagIds.add(tagId);

        tagAdminService.review(tagId, 1);
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT review_status FROM tag WHERE id=?", Integer.class, tagId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT status FROM tag WHERE id=?", Integer.class, tagId));
        assertTrue(tagService.list(TagType.INTEREST, 1).stream()
                .anyMatch(tag -> tag.getId().equals(tagId)), "审核通过后应进入公共标签字典");

        tagAdminService.review(tagId, 2);
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT review_status FROM tag WHERE id=?", Integer.class, tagId));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT status FROM tag WHERE id=?", Integer.class, tagId));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag WHERE student_id=? AND tag_id=?",
                Long.class, studentId, tagId), "驳回不得删除已有学生关联");
    }

    // ---------- 5. AI 结果校验 ----------

    @Test
    void AI正常分类_返回推荐分类() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);
        Long category = categoryId(TagType.INTEREST);
        when(aiServiceClient.classifyTag(anyString(), anyInt(), any(), anyList()))
                .thenReturn(aiResult(TagType.INTEREST, category, 0.92D));

        CustomTagClassifyVO vo = customTagService.classify(classifyDTO("飞盘" + SEQ.incrementAndGet(), TagType.INTEREST));

        assertTrue(vo.isAiAvailable());
        assertEquals(category, vo.getCategoryId());
        assertEquals(jdbcTemplate.queryForObject(
                "SELECT category_name FROM tag_category WHERE id=?", String.class, category),
                vo.getCategoryName());
        assertEquals(0.92D, vo.getConfidence());
        assertFalse(vo.isTypeMismatch());
    }

    @Test
    void AI推荐跨类型_标记类型不一致() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);
        Long skillCategory = categoryId(TagType.SKILL);
        when(aiServiceClient.classifyTag(anyString(), anyInt(), any(), anyList()))
                .thenReturn(aiResult(TagType.SKILL, skillCategory, 0.8D));

        CustomTagClassifyVO vo = customTagService.classify(classifyDTO("视频剪辑" + SEQ.incrementAndGet(), TagType.INTEREST));

        assertTrue(vo.isAiAvailable());
        assertTrue(vo.isTypeMismatch());
        assertEquals(TagType.SKILL, vo.getTagType());
        assertEquals(skillCategory, vo.getCategoryId());
    }

    @Test
    void AI返回不存在的分类_降级为本地兜底分类() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);
        when(aiServiceClient.classifyTag(anyString(), anyInt(), any(), anyList()))
                .thenReturn(aiResult(TagType.INTEREST, 9_999_999L, 0.9D));

        CustomTagClassifyVO vo = customTagService.classify(classifyDTO("异常分类" + SEQ.incrementAndGet(), TagType.INTEREST));

        assertFalse(vo.isAiAvailable());
        assertEquals(fallbackCategoryId(TagType.INTEREST), vo.getCategoryId());
        assertEquals("其他兴趣", vo.getCategoryName());
        assertEquals(0D, vo.getConfidence());
    }

    @Test
    void AI服务异常_不影响手动分类() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);
        when(aiServiceClient.classifyTag(anyString(), anyInt(), any(), anyList()))
                .thenThrow(new BusinessException("AI 服务响应超时，请稍后重试"));

        CustomTagClassifyVO vo = customTagService.classify(classifyDTO("超时标签" + SEQ.incrementAndGet(), TagType.SKILL));

        assertFalse(vo.isAiAvailable());
        assertEquals(fallbackCategoryId(TagType.SKILL), vo.getCategoryId());
        assertEquals("其他技能", vo.getCategoryName());
        assertEquals(TagType.SKILL, vo.getTagType());
    }

    // ---------- 6. 输入与分类安全校验 ----------

    @Test
    void 非法输入_空名称超长名称特殊字符均拒绝() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);
        Long category = categoryId(TagType.INTEREST);

        assertThrows(BusinessException.class, () -> customTagService.save(saveDTO("   ", TagType.INTEREST, category)));
        assertThrows(BusinessException.class, () -> customTagService.save(
                saveDTO("超长".repeat(26), TagType.INTEREST, category)));
        assertThrows(BusinessException.class, () -> customTagService.save(
                saveDTO("<script>alert(1)</script>", TagType.INTEREST, category)));
        assertThrows(BusinessException.class, () -> customTagService.save(
                saveDTO("非法类型", 3, category)));
    }

    @Test
    void 分类不存在或类型不一致_拒绝保存() {
        long userId = createUser();
        createStudent(userId);
        setAuth(userId);
        String name = "分类校验" + SEQ.incrementAndGet();

        assertThrows(BusinessException.class, () -> customTagService.save(
                saveDTO(name, TagType.INTEREST, 9_999_999L)));
        assertThrows(BusinessException.class, () -> customTagService.save(
                saveDTO(name, TagType.INTEREST, categoryId(TagType.SKILL))));
    }
}
