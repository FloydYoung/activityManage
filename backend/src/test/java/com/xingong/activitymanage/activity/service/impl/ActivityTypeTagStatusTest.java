package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.TagType;
import com.xingong.activitymanage.activity.dto.ActivityConditionDTO;
import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.dto.ActivityTypeDTO;
import com.xingong.activitymanage.activity.dto.ActivityTypeQuery;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
import com.xingong.activitymanage.activity.dto.TagAdminQuery;
import com.xingong.activitymanage.activity.dto.TagSaveDTO;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.service.ActivityTypeService;
import com.xingong.activitymanage.activity.service.TagAdminService;
import com.xingong.activitymanage.activity.service.TagService;
import com.xingong.activitymanage.activity.vo.ActivityConditionOptionVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionVO;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
import com.xingong.activitymanage.activity.vo.ActivityTypeVO;
import com.xingong.activitymanage.activity.vo.TagAdminVO;
import com.xingong.activitymanage.activity.vo.TagVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.student.dto.StudentTagUpdateDTO;
import com.xingong.activitymanage.student.service.StudentTagService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 第七阶段：活动类型与标签启停、引用保护、历史数据保留测试。
 */
@SpringBootTest
class ActivityTypeTagStatusTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private ActivityTypeService activityTypeService;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private TagAdminService tagAdminService;

    @Autowired
    private TagService tagService;

    @Autowired
    private StudentTagService studentTagService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> typeIds = new ArrayList<>();
    private final List<Long> tagIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> studentIds = new ArrayList<>();

    private long adminUserId;

    @BeforeEach
    void setUp() {
        adminUserId = createUser("p7admin");
        setAuth(adminUserId, "ADMIN");
    }

    @AfterEach
    void cleanup() {
        for (long aid : activityIds) {
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='MAJOR' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='GRADE' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='CLASS' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE requirement_type='SKILL' AND activity_id=?", aid);
            jdbcTemplate.update("DELETE FROM activity WHERE id=?", aid);
        }
        for (long sid : studentIds) {
            jdbcTemplate.update("DELETE FROM student_tag WHERE student_id=?", sid);
            jdbcTemplate.update("DELETE FROM student WHERE id=?", sid);
        }
        for (long tid : typeIds) {
            jdbcTemplate.update("DELETE FROM activity_type WHERE id=?", tid);
        }
        for (long tid : tagIds) {
            jdbcTemplate.update("DELETE FROM activity_requirement WHERE tag_id=?", tid);
            jdbcTemplate.update("DELETE FROM student_tag WHERE tag_id=?", tid);
            jdbcTemplate.update("DELETE FROM tag WHERE id=?", tid);
        }
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        activityIds.clear();
        studentIds.clear();
        typeIds.clear();
        tagIds.clear();
        userIds.clear();
        SecurityContextHolder.clearContext();
    }

    // ---------- 夹具 ----------

    private long createUser(String prefix) {
        int s = SEQ.incrementAndGet();
        String username = prefix + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P7类型标签测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long createStudent(long userId) {
        int s = SEQ.incrementAndGet();
        String no = "P7T" + s;
        jdbcTemplate.update("INSERT INTO student(user_id, student_no, class_id) VALUES(?,?,3)", userId, no);
        Long sid = jdbcTemplate.queryForObject("SELECT id FROM student WHERE user_id=?", Long.class, userId);
        studentIds.add(sid);
        return sid;
    }

    private long createType(String codeSuffix, String name, Integer status) {
        ActivityTypeDTO dto = new ActivityTypeDTO();
        dto.setTypeCode("P7" + codeSuffix + SEQ.incrementAndGet());
        dto.setTypeName(name + SEQ.incrementAndGet());
        dto.setSortOrder(0);
        dto.setStatus(status);
        Long id = activityTypeService.add(dto);
        typeIds.add(id);
        return id;
    }

    private long createTag(String name, int tagType, Integer status) {
        TagSaveDTO dto = new TagSaveDTO();
        dto.setTagName(name + SEQ.incrementAndGet());
        dto.setTagType(tagType);
        dto.setSortOrder(0);
        dto.setStatus(status);
        Long id = tagAdminService.add(dto);
        tagIds.add(id);
        return id;
    }

    private long createDraftActivity(long typeId, long creatorId) {
        int s = SEQ.incrementAndGet();
        String name = "P7类型标签活动" + s;
        LocalDateTime start = LocalDateTime.now().plusDays(3).withNano(0);
        String startStr = start.format(FMT);
        String endStr = start.plusHours(2).format(FMT);
        String signupEnd = start.minusDays(1).format(FMT);
        jdbcTemplate.update(
                "INSERT INTO activity(activity_name, type_id, description, location, start_time, end_time, "
                        + "signup_start_time, signup_end_time, max_participants, status, creator_id) "
                        + "VALUES(?,?,'测试','慈溪校区',?,?,NULL,?,100,0,?)",
                name, typeId, startStr, endStr, signupEnd, creatorId);
        Long aid = jdbcTemplate.queryForObject("SELECT id FROM activity WHERE activity_name=?", Long.class, name);
        activityIds.add(aid);
        return aid;
    }

    private ActivityUpdateDTO draftUpdate(long typeId, String name) {
        LocalDateTime start = LocalDateTime.now().plusDays(3).withNano(0);
        ActivityUpdateDTO dto = new ActivityUpdateDTO();
        dto.setActivityName(name);
        dto.setTypeId(typeId);
        dto.setDescription("测试");
        dto.setLocation("慈溪校区");
        dto.setStartTime(start);
        dto.setEndTime(start.plusHours(2));
        dto.setSignupEndTime(start.minusDays(1));
        dto.setMaxParticipants(100);
        return dto;
    }

    private void setAuth(long userId, String... roles) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p7type");
        loginUser.setRoles(List.of(roles));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void updateStatus(long id, int status) {
        ActivityTypeVO current = activityTypeService.getById(id);
        ActivityTypeDTO dto = new ActivityTypeDTO();
        dto.setTypeCode(current.getTypeCode());
        dto.setTypeName(current.getTypeName());
        dto.setSortOrder(current.getSortOrder());
        dto.setStatus(status);
        activityTypeService.update(id, dto);
    }

    private void updateTagStatus(long id, int status) {
        TagAdminVO current = tagAdminService.getById(id);
        TagSaveDTO dto = new TagSaveDTO();
        dto.setTagName(current.getTagName());
        dto.setTagType(current.getTagType());
        dto.setSortOrder(current.getSortOrder());
        dto.setStatus(status);
        tagAdminService.update(id, dto);
    }

    // ---------- 活动类型 ----------

    @Test
    void 活动类型_新增默认启用_可停用再启用() {
        long id = createType("DEF", "默认启用类型", null);
        ActivityTypeVO created = activityTypeService.getById(id);
        assertEquals(1, created.getStatus());
        assertEquals(0L, created.getActivityCount());

        updateStatus(id, 0);
        assertEquals(0, activityTypeService.getById(id).getStatus());

        ActivityTypeQuery query = new ActivityTypeQuery();
        query.setStatus(0);
        query.setPageSize(100);
        assertTrue(activityTypeService.page(query).getRows().stream().anyMatch(t -> t.getId() == id));

        updateStatus(id, 1);
        assertEquals(1, activityTypeService.getById(id).getStatus());
    }

    @Test
    void 活动类型_停用后新活动不可选_草稿可保留原类型() {
        long enabledType = createType("ON", "启用类型", null);
        long disabledType = createType("OFF", "停用类型", null);
        updateStatus(disabledType, 0);
        long activityId = createDraftActivity(enabledType, adminUserId);

        ActivityCreateDTO create = new ActivityCreateDTO();
        create.setActivityName("P7新活动" + SEQ.incrementAndGet());
        create.setTypeId(disabledType);
        create.setStartTime(LocalDateTime.now().plusDays(5).withNano(0));
        create.setEndTime(LocalDateTime.now().plusDays(5).plusHours(2).withNano(0));
        create.setSignupEndTime(LocalDateTime.now().plusDays(4).withNano(0));
        create.setMaxParticipants(20);
        BusinessException ex = assertThrows(BusinessException.class, () -> activityService.create(create));
        assertTrue(ex.getMessage().contains("停用"));

        // 草稿把自身类型停用后，仍可保存（不切换类型）
        updateStatus(enabledType, 0);
        activityService.update(activityId, draftUpdate(enabledType, "P7草稿保留" + SEQ.incrementAndGet()));
        assertEquals(enabledType, activityService.getDetail(activityId).getTypeId());

        // 切换到另一个停用类型则拒绝
        BusinessException switchEx = assertThrows(BusinessException.class,
                () -> activityService.update(activityId, draftUpdate(disabledType, "P7切换停用" + SEQ.incrementAndGet())));
        assertTrue(switchEx.getMessage().contains("停用"));
    }

    @Test
    void 活动类型_被引用禁止改编码_可改名称排序_删除提示停用() {
        long typeId = createType("REF", "被引用类型", null);
        createDraftActivity(typeId, adminUserId);
        ActivityTypeVO current = activityTypeService.getById(typeId);
        assertEquals(1L, current.getActivityCount());

        ActivityTypeDTO changeCode = new ActivityTypeDTO();
        changeCode.setTypeCode("P7CHANGED" + SEQ.incrementAndGet());
        changeCode.setTypeName(current.getTypeName());
        changeCode.setSortOrder(current.getSortOrder());
        changeCode.setStatus(current.getStatus());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityTypeService.update(typeId, changeCode));
        assertTrue(ex.getMessage().contains("类型编码"));

        String newName = "P7改名" + SEQ.incrementAndGet();
        ActivityTypeDTO changeName = new ActivityTypeDTO();
        changeName.setTypeCode(current.getTypeCode());
        changeName.setTypeName(newName);
        changeName.setSortOrder(9);
        changeName.setStatus(current.getStatus());
        activityTypeService.update(typeId, changeName);
        ActivityTypeVO updated = activityTypeService.getById(typeId);
        assertEquals(newName, updated.getTypeName());
        assertEquals(9, updated.getSortOrder());

        BusinessException deleteEx = assertThrows(BusinessException.class,
                () -> activityTypeService.delete(typeId));
        assertTrue(deleteEx.getMessage().contains("请停用"));
    }

    @Test
    void 成长画像关键类型_禁止改编码与删除() {
        Long volunteerId = jdbcTemplate.queryForObject(
                "SELECT id FROM activity_type WHERE type_code='VOLUNTEER'", Long.class);
        ActivityTypeVO volunteer = activityTypeService.getById(volunteerId);

        ActivityTypeDTO changeCode = new ActivityTypeDTO();
        changeCode.setTypeCode("VOLUNTEER_NEW");
        changeCode.setTypeName(volunteer.getTypeName());
        changeCode.setSortOrder(volunteer.getSortOrder());
        changeCode.setStatus(volunteer.getStatus());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityTypeService.update(volunteerId, changeCode));
        assertTrue(ex.getMessage().contains("成长画像"));

        BusinessException deleteEx = assertThrows(BusinessException.class,
                () -> activityTypeService.delete(volunteerId));
        assertTrue(deleteEx.getMessage().contains("成长画像"));
    }

    @Test
    void 未引用且非关键类型_可删除() {
        long typeId = createType("DEL", "可删除类型", null);
        activityTypeService.delete(typeId);
        typeIds.remove(typeId);
        assertThrows(BusinessException.class, () -> activityTypeService.getById(typeId));
    }

    // ---------- 标签管理 ----------

    @Test
    void 标签_新增默认启用_同类型重名拒绝_跨类型同名允许() {
        String name = "P7标签" + SEQ.incrementAndGet();
        TagSaveDTO first = new TagSaveDTO();
        first.setTagName(name);
        first.setTagType(TagType.INTEREST);
        Long interestId = tagAdminService.add(first);
        tagIds.add(interestId);
        assertEquals(1, tagAdminService.getById(interestId).getStatus());

        TagSaveDTO duplicate = new TagSaveDTO();
        duplicate.setTagName(name);
        duplicate.setTagType(TagType.INTEREST);
        BusinessException ex = assertThrows(BusinessException.class, () -> tagAdminService.add(duplicate));
        assertTrue(ex.getMessage().contains("同名"));

        TagSaveDTO otherType = new TagSaveDTO();
        otherType.setTagName(name);
        otherType.setTagType(TagType.SKILL);
        Long skillId = tagAdminService.add(otherType);
        tagIds.add(skillId);
        assertNotNull(tagAdminService.getById(skillId));
    }

    @Test
    void 标签_被引用禁止改类型与删除_可停用() {
        long userId = createUser("p7stu");
        long studentId = createStudent(userId);
        long tagId = createTag("P7被引用标签", TagType.INTEREST, null);
        jdbcTemplate.update("INSERT INTO student_tag(student_id, tag_id) VALUES(?,?)", studentId, tagId);
        TagAdminVO current = tagAdminService.getById(tagId);
        assertEquals(1L, current.getStudentRefCount());

        TagSaveDTO changeType = new TagSaveDTO();
        changeType.setTagName(current.getTagName());
        changeType.setTagType(TagType.SKILL);
        changeType.setSortOrder(current.getSortOrder());
        changeType.setStatus(current.getStatus());
        BusinessException ex = assertThrows(BusinessException.class,
                () -> tagAdminService.update(tagId, changeType));
        assertTrue(ex.getMessage().contains("标签类型"));

        BusinessException deleteEx = assertThrows(BusinessException.class,
                () -> tagAdminService.delete(tagId));
        assertTrue(deleteEx.getMessage().contains("请停用"));

        updateTagStatus(tagId, 0);
        assertEquals(0, tagAdminService.getById(tagId).getStatus());
        assertEquals(1L, tagAdminService.getById(tagId).getStudentRefCount());
    }

    @Test
    void 未引用标签_可删除_分页支持类型状态过滤() {
        long tagId = createTag("P7可删标签", TagType.SKILL, null);
        TagAdminQuery query = new TagAdminQuery();
        query.setTagType(TagType.SKILL);
        query.setStatus(1);
        query.setPageSize(100);
        assertTrue(tagAdminService.page(query).getRows().stream().anyMatch(t -> t.getId() == tagId));

        tagAdminService.delete(tagId);
        tagIds.remove(tagId);
        assertThrows(BusinessException.class, () -> tagAdminService.getById(tagId));
    }

    // ---------- 学生标签 ----------

    @Test
    void 学生标签_已选被停用可保留_新增停用拒绝_移除允许() {
        long userId = createUser("p7tagstu");
        long studentId = createStudent(userId);
        long keepId = createTag("P7保留标签", TagType.INTEREST, null);
        long otherId = createTag("P7新增停用标签", TagType.INTEREST, null);

        setAuth(userId, "STUDENT");
        StudentTagUpdateDTO initial = new StudentTagUpdateDTO();
        initial.setInterestTagIds(List.of(keepId));
        studentTagService.updateMyTags(initial);

        updateTagStatus(keepId, 0);
        // 已关联的停用标签继续保留
        StudentTagUpdateDTO keep = new StudentTagUpdateDTO();
        keep.setInterestTagIds(List.of(keepId));
        studentTagService.updateMyTags(keep);
        assertEquals(1, studentTagService.getMyTags().getInterestTags().size());
        assertEquals(Integer.valueOf(0), studentTagService.getMyTags().getInterestTags().get(0).getStatus());

        // 新增一个未关联的停用标签 -> 拒绝
        updateTagStatus(otherId, 0);
        StudentTagUpdateDTO addDisabled = new StudentTagUpdateDTO();
        addDisabled.setInterestTagIds(List.of(keepId, otherId));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> studentTagService.updateMyTags(addDisabled));
        assertTrue(ex.getMessage().contains("停用"));

        // 移除停用标签 -> 允许
        StudentTagUpdateDTO remove = new StudentTagUpdateDTO();
        remove.setInterestTagIds(List.of());
        studentTagService.updateMyTags(remove);
        assertTrue(studentTagService.getMyTags().getInterestTags().isEmpty());
        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_tag WHERE student_id=?", Long.class, studentId));
    }

    // ---------- 活动条件 ----------

    @Test
    void 条件_保留已停用技能标签_新增停用拒绝_选项仅启用() {
        long typeId = createType("COND", "条件类型", null);
        long activityId = createDraftActivity(typeId, adminUserId);
        long keepSkill = createTag("P7条件保留", TagType.SKILL, null);
        long blockedSkill = createTag("P7条件新增停用", TagType.SKILL, null);

        ActivityConditionDTO initial = new ActivityConditionDTO();
        initial.setSkillIds(List.of(keepSkill));
        activityService.saveConditions(activityId, initial);

        updateTagStatus(keepSkill, 0);
        updateTagStatus(blockedSkill, 0);

        // 已关联的停用标签继续保存
        ActivityConditionDTO keep = new ActivityConditionDTO();
        keep.setSkillIds(List.of(keepSkill));
        activityService.saveConditions(activityId, keep);
        ActivityConditionVO conditions = activityService.getConditions(activityId);
        assertEquals(List.of(keepSkill), conditions.getSkillIds());
        assertEquals(1, conditions.getSkillTagDetails().size());
        assertEquals(Integer.valueOf(0), conditions.getSkillTagDetails().get(0).getStatus());

        // 新增停用标签 -> 拒绝
        ActivityConditionDTO addDisabled = new ActivityConditionDTO();
        addDisabled.setSkillIds(List.of(keepSkill, blockedSkill));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> activityService.saveConditions(activityId, addDisabled));
        assertTrue(ex.getMessage().contains("停用"));

        // 条件选项只含启用标签
        ActivityConditionOptionVO options = activityService.getConditionOptions();
        assertTrue(options.getSkillTags().stream().noneMatch(t -> t.getId() == keepSkill));
        assertTrue(options.getSkillTags().stream().noneMatch(t -> t.getId() == blockedSkill));
    }

    @Test
    void 历史活动与详情_停用类型和标签后仍正常展示() {
        long typeId = createType("HIS", "历史类型", null);
        long activityId = createDraftActivity(typeId, adminUserId);
        long skillId = createTag("P7历史技能", TagType.SKILL, null);
        ActivityConditionDTO conditions = new ActivityConditionDTO();
        conditions.setSkillIds(List.of(skillId));
        activityService.saveConditions(activityId, conditions);

        updateStatus(typeId, 0);
        updateTagStatus(skillId, 0);

        ActivityDetailVO detail = activityService.getDetail(activityId);
        assertNotNull(detail.getTypeName());
        assertEquals(typeId, detail.getTypeId());
        assertEquals(List.of(skillId), detail.getConditions().getSkillIds());
        assertEquals(1, detail.getConditions().getSkillNames().size());
    }

    // ---------- 字典接口 ----------

    @Test
    void 标签字典_默认不含停用标签() {
        long tagId = createTag("P7字典停用", TagType.INTEREST, null);
        updateTagStatus(tagId, 0);

        List<TagVO> enabled = tagService.list(TagType.INTEREST);
        assertTrue(enabled.stream().noneMatch(t -> t.getId() == tagId));

        List<TagVO> all = tagService.list(TagType.INTEREST, null);
        assertTrue(all.stream().anyMatch(t -> t.getId() == tagId && t.getStatus() == 0));
    }
}
