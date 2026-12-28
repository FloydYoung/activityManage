package com.xingong.activitymanage.framework.security;

import com.xingong.activitymanage.activity.controller.ActivityController;
import com.xingong.activitymanage.activity.controller.ActivityResultController;
import com.xingong.activitymanage.activity.controller.ActivityTypeController;
import com.xingong.activitymanage.activity.controller.AttendanceController;
import com.xingong.activitymanage.activity.controller.CustomTagController;
import com.xingong.activitymanage.activity.controller.DashboardController;
import com.xingong.activitymanage.activity.controller.EvaluationController;
import com.xingong.activitymanage.activity.controller.RegistrationController;
import com.xingong.activitymanage.activity.controller.StudentActivityController;
import com.xingong.activitymanage.ai.controller.AiGatewayController;
import com.xingong.activitymanage.activity.controller.TagAdminController;
import com.xingong.activitymanage.activity.controller.TagCategoryController;
import com.xingong.activitymanage.activity.controller.TagController;
import com.xingong.activitymanage.notice.controller.AnnouncementController;
import com.xingong.activitymanage.notice.controller.NoticeController;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.schedule.controller.ScheduleController;
import com.xingong.activitymanage.student.controller.GrowthProfileController;
import com.xingong.activitymanage.student.controller.RecommendationController;
import com.xingong.activitymanage.student.controller.StudentProfileController;
import com.xingong.activitymanage.student.controller.StudentTagController;
import com.xingong.activitymanage.system.controller.AuthController;
import com.xingong.activitymanage.system.controller.ClassController;
import com.xingong.activitymanage.system.controller.GradeController;
import com.xingong.activitymanage.system.controller.MajorController;
import com.xingong.activitymanage.system.controller.RoleController;
import com.xingong.activitymanage.system.controller.StudentController;
import com.xingong.activitymanage.system.controller.StudentImportController;
import com.xingong.activitymanage.system.controller.SystemController;
import com.xingong.activitymanage.system.controller.UserController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 全角色接口权限矩阵（Phase 14-2，API 冻结基线）。
 *
 * <p>逐个 Controller 方法核对 {@link RequiresRole} 声明，并对每个角色实际调用
 * {@link RoleCheckAspect#checkRole} 验证放行/拒绝。任何一次越权放开或误加限制都会让本测试失败，
 * 是 Web + 后端 API 冻结后的回归护栏。</p>
 */
@SpringBootTest
class ApiPermissionMatrixTest {

    private static final String A = "ADMIN";
    private static final String O = "ACTIVITY_OWNER";
    private static final String S = "STUDENT";

    /** 允许不带 @RequiresRole 的方法（匿名或仅需登录） */
    private static final Set<String> NO_ANNOTATION_ALLOWLIST =
            Set.of("AuthController#login", "AuthController#logout", "AuthController#info",
                    // 小程序账号密码登录：与 login 同类，调用时尚无 token；
                    // 学生 / 活动负责人角色由 WxAuthServiceImpl 内部校验。
                    "AuthController#miniLogin",
                    // 微信登录入口：与 login 同类，调用时尚无 token，本身不承载角色语义；
                    // 其可进入的业务能力完全由签发出来的 JWT + Redis LoginUser 决定。
                    "AuthController#wxLogin", "AuthController#wxBind",
                    // 当前登录用户修改密码：所有已登录角色可用，角色在 JWT 中已确定
                    "AuthController#changePassword");

    /** 期望矩阵：Controller#方法 → 允许的角色集合 */
    private static final Map<String, Set<String>> EXPECTED = new LinkedHashMap<>();

    private static void expect(String key, String... roles) {
        EXPECTED.put(key, new LinkedHashSet<>(List.of(roles)));
    }

    static {
        // ---- 活动主体 ----
        expect("ActivityController#create", A, O);
        expect("ActivityController#update", A, O);
        expect("ActivityController#delete", A, O);
        expect("ActivityController#updateInterestTags", A, O);
        expect("ActivityController#page", A, O, S);
        expect("ActivityController#getDetail", A, O, S);
        expect("ActivityController#getConditions", A, O, S);
        expect("ActivityController#conditionOptions", A, O);
        expect("ActivityController#saveConditions", A, O);
        expect("ActivityController#submit", A, O);
        expect("ActivityController#audit", A);
        expect("ActivityController#cancel", A, O);
        expect("ActivityController#postpone", A, O);
        expect("ActivityController#changeKeyInfo", A, O);
        expect("ActivityController#archive", A, O);
        expect("ActivityController#changes", A, O);
        expect("ActivityController#stats", A, O);
        expect("ActivityController#export", A, O);
        // ---- 活动负责人 ----
        expect("ActivityController#ownerCandidates", A);
        expect("ActivityController#changeOwner", A);
        expect("ActivityController#ownerHistory", A, O);
        // ---- 活动海报 ----
        expect("ActivityController#uploadPoster", A, O);
        expect("ActivityController#deleteUnattachedPoster", A, O);
        expect("ActivityController#attachPoster", A, O);
        expect("ActivityController#removePoster", A, O);
        // ---- 首页统计 ----
        expect("DashboardController#stats", A, O);
        expect("DashboardController#export", A, O);
        // ---- 报名 ----
        expect("RegistrationController#register", S);
        expect("RegistrationController#cancel", S);
        expect("RegistrationController#confirm", S);
        expect("RegistrationController#getMy", S);
        expect("RegistrationController#checkConflict", S);
        expect("RegistrationController#cancelByManager", A, O);
        expect("RegistrationController#confirmByManager", A, O);
        expect("RegistrationController#cancelPendingByManager", A, O);
        expect("RegistrationController#page", A, O);
        expect("RegistrationController#stats", A, O);
        expect("RegistrationController#export", A, O);
        // ---- 签到 ----
        expect("AttendanceController#candidates", A, O);
        expect("AttendanceController#manualSignIn", A, O);
        expect("AttendanceController#getMy", S);
        expect("AttendanceController#page", A, O);
        expect("AttendanceController#stats", A, O);
        expect("AttendanceController#export", A, O);
        expect("AttendanceController#revokeSignIn", A, O);
        // ---- 评价 ----
        expect("EvaluationController#create", S);
        expect("EvaluationController#getMy", S);
        expect("EvaluationController#page", A, O);
        expect("EvaluationController#stats", A, O);
        // ---- 成果照片 ----
        expect("ActivityResultController#upload", A, O);
        expect("ActivityResultController#list", A, O, S);
        expect("ActivityResultController#delete", A, O);
        // ---- 学生自助 ----
        expect("StudentActivityController#page", S);
        expect("StudentTagController#getMyTags", S);
        expect("StudentTagController#updateMyTags", S);
        expect("CustomTagController#classify", S);
        expect("CustomTagController#save", S);
        expect("StudentProfileController#getMyProfile", S);
        expect("GrowthProfileController#getProfile", S);
        expect("RecommendationController#recommend", S);
        expect("ScheduleController#importSchedule", S);
        expect("ScheduleController#getMySchedule", S);
        expect("ScheduleController#importErrors", S);
        // ---- 活动类型与标签 ----
        expect("ActivityTypeController#page", A, O, S);
        expect("ActivityTypeController#getById", A, O, S);
        expect("ActivityTypeController#add", A);
        expect("ActivityTypeController#update", A);
        expect("ActivityTypeController#delete", A);
        expect("TagController#list", A, O, S);
        expect("TagController#categoryList", A, O, S);
        // AI 网关测试接口：仅 ADMIN，前端只调用 Spring Boot，不直连 Python AI 服务
        expect("AiGatewayController#testGeneration", A);
        expect("AiGatewayController#testStructuredGeneration", A);
        // 活动策划助手与活动兴趣标签建议面向活动负责人；AI 连通性测试接口仍保持 ADMIN-only
        expect("AiGatewayController#generateActivityPlan", A, O);
        expect("AiGatewayController#generateActivityInterestTags", A, O);
        expect("AiGatewayController#analyzeActivityFeedback", A, O);
        // 标签管理走系统管理入口，仅 ADMIN
        expect("TagAdminController#page", A);
        expect("TagAdminController#getById", A);
        expect("TagAdminController#add", A);
        expect("TagAdminController#update", A);
        expect("TagAdminController#delete", A);
        expect("TagAdminController#review", A);
        expect("TagCategoryController#list", A);
        expect("TagCategoryController#getById", A);
        expect("TagCategoryController#add", A);
        expect("TagCategoryController#update", A);
        expect("TagCategoryController#delete", A);
        // ---- 组织与用户管理（ADMIN-only）----
        expect("MajorController#list", A);
        expect("MajorController#getById", A);
        expect("MajorController#add", A);
        expect("MajorController#update", A);
        expect("MajorController#delete", A);
        expect("GradeController#list", A);
        expect("GradeController#getById", A);
        expect("GradeController#add", A);
        expect("GradeController#update", A);
        expect("GradeController#delete", A);
        expect("ClassController#list", A);
        expect("ClassController#getById", A);
        expect("ClassController#add", A);
        expect("ClassController#update", A);
        expect("ClassController#delete", A);
        expect("StudentController#page", A);
        expect("StudentController#getById", A);
        expect("StudentController#profile", A);
        expect("StudentController#pageActivities", A);
        expect("StudentController#pageEvaluations", A);
        expect("StudentController#create", A);
        expect("StudentController#update", A);
        expect("StudentController#delete", A);
        expect("StudentController#consistencyCheck", A);
        expect("StudentImportController#template", A);
        expect("StudentImportController#preview", A);
        expect("StudentImportController#confirm", A);
        expect("StudentImportController#result", A);
        expect("StudentImportController#credentials", A);
        expect("StudentImportController#failures", A);
        expect("UserController#page", A);
        expect("UserController#getById", A);
        expect("UserController#create", A);
        expect("UserController#update", A);
        expect("UserController#updateStatus", A);
        expect("UserController#resetPassword", A);
        expect("UserController#getRoles", A);
        expect("UserController#assignRoles", A);
        expect("UserController#delete", A);
        expect("RoleController#list", A);
        // ---- 公告管理（ADMIN）----
        expect("AnnouncementController#page", A);
        expect("AnnouncementController#detail", A);
        expect("AnnouncementController#create", A);
        expect("AnnouncementController#update", A);
        expect("AnnouncementController#delete", A);
        expect("AnnouncementController#preview", A);
        expect("AnnouncementController#send", A);
        // ---- 站内通知（仅本人数据）----
        expect("NoticeController#page", A, O, S);
        expect("NoticeController#unreadCount", A, O, S);
        expect("NoticeController#markRead", A, O, S);
        expect("NoticeController#markAllRead", A, O, S);
        // ---- 系统 ----
        expect("SystemController#dbCheck", A);
        expect("AuthController#adminOnly", A);
    }

    private static final List<Class<?>> CONTROLLERS = List.of(
            AiGatewayController.class,
            ActivityController.class, ActivityResultController.class, ActivityTypeController.class,
            AttendanceController.class, DashboardController.class, EvaluationController.class, RegistrationController.class,
            StudentActivityController.class, TagController.class, TagAdminController.class,
            TagCategoryController.class, CustomTagController.class,
            AnnouncementController.class, NoticeController.class,
            ScheduleController.class,
            RecommendationController.class, StudentProfileController.class, StudentTagController.class,
            GrowthProfileController.class,
            AuthController.class, ClassController.class, GradeController.class, MajorController.class,
            RoleController.class, StudentController.class, StudentImportController.class,
            SystemController.class, UserController.class);

    @Autowired
    private RoleCheckAspect roleCheckAspect;

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    private void setAuth(String role) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(1L);
        loginUser.setUsername("p14matrix");
        loginUser.setRoles(List.of(role));
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    /** 收集被测 Controller 的全部业务方法（跳过 Object 继承与编译器生成的桥接方法） */
    private List<Method> endpointMethods() {
        List<Method> methods = new ArrayList<>();
        for (Class<?> clazz : CONTROLLERS) {
            for (Method m : clazz.getDeclaredMethods()) {
                if (m.isSynthetic() || m.isBridge() || Modifier.isStatic(m.getModifiers())) {
                    continue;
                }
                methods.add(m);
            }
        }
        return methods;
    }

    private String keyOf(Method m) {
        return m.getDeclaringClass().getSimpleName() + "#" + m.getName();
    }

    // ---------- 1. 声明面：@RequiresRole 必须与冻结矩阵一致 ----------

    @Test
    void 接口角色声明_与冻结矩阵完全一致() {
        Set<String> seen = new TreeSet<>();
        List<String> mismatches = new ArrayList<>();
        List<String> unannotated = new ArrayList<>();

        for (Method m : endpointMethods()) {
            String key = keyOf(m);
            RequiresRole annotation = m.getAnnotation(RequiresRole.class);
            if (annotation == null) {
                if (!NO_ANNOTATION_ALLOWLIST.contains(key)) {
                    unannotated.add(key);
                }
                continue;
            }
            seen.add(key);
            Set<String> actual = new LinkedHashSet<>(List.of(annotation.value()));
            Set<String> expected = EXPECTED.get(key);
            if (expected == null) {
                mismatches.add(key + " 未登记在冻结矩阵中（实际 = " + actual + "）");
            } else if (!expected.equals(actual)) {
                mismatches.add(key + " 期望 " + expected + "，实际 " + actual);
            }
        }

        assertTrue(unannotated.isEmpty(), "以下接口缺少 @RequiresRole 且不在白名单：" + unannotated);
        assertTrue(mismatches.isEmpty(), "接口角色声明与冻结矩阵不一致：" + mismatches);

        Set<String> missing = new TreeSet<>(EXPECTED.keySet());
        missing.removeAll(seen);
        assertTrue(missing.isEmpty(), "冻结矩阵中登记的接口在代码里找不到：" + missing);
    }

    // ---------- 2. 运行面：切面按角色真实放行/拒绝 ----------

    @Test
    void 三角色访问_放行与拒绝矩阵正确() {
        List<String> failures = new ArrayList<>();

        for (Method m : endpointMethods()) {
            RequiresRole annotation = m.getAnnotation(RequiresRole.class);
            if (annotation == null) {
                continue;
            }
            String key = keyOf(m);
            Set<String> allowed = new LinkedHashSet<>(List.of(annotation.value()));

            for (String role : List.of(A, O, S)) {
                setAuth(role);
                boolean shouldPass = allowed.contains(role);
                boolean passed;
                try {
                    roleCheckAspect.checkRole(annotation);
                    passed = true;
                } catch (BusinessException ex) {
                    passed = false;
                    if (ex.getCode() != ResultCode.FORBIDDEN.getCode()) {
                        failures.add(key + " 角色 " + role + " 抛出非 403 业务码：" + ex.getCode());
                        continue;
                    }
                }
                if (passed != shouldPass) {
                    failures.add(key + " 角色 " + role + (shouldPass ? " 应放行却被拒" : " 应拒绝却放行"));
                }
            }
        }

        assertTrue(failures.isEmpty(), "权限矩阵运行结果不符：" + failures);
    }

    @Test
    void 未登录_所有受保护接口返回401() {
        List<String> failures = new ArrayList<>();
        SecurityContextHolder.clearContext();

        for (Method m : endpointMethods()) {
            RequiresRole annotation = m.getAnnotation(RequiresRole.class);
            if (annotation == null) {
                continue;
            }
            BusinessException ex = assertThrows(BusinessException.class,
                    () -> roleCheckAspect.checkRole(annotation), keyOf(m) + " 未登录应被拦截");
            if (ex.getCode() != ResultCode.UNAUTHORIZED.getCode()) {
                failures.add(keyOf(m) + " 期望 401，实际 " + ex.getCode());
            }
        }

        assertTrue(failures.isEmpty(), failures.toString());
    }

    // ---------- 3. 角色隔离硬约束 ----------

    @Test
    void 学生_只能访问三端共用的只读接口() {
        Set<String> studentEndpoints = new TreeSet<>();
        List<String> leaked = new ArrayList<>();

        for (Map.Entry<String, Set<String>> e : EXPECTED.entrySet()) {
            if (!e.getValue().contains(S)) {
                continue;
            }
            studentEndpoints.add(e.getKey());
            // 学生接口要么是三端共用的只读接口，要么是纯学生自助接口
            if (!e.getValue().equals(Set.of(A, O, S)) && !e.getValue().equals(Set.of(S))) {
                leaked.add(e.getKey() + " -> " + e.getValue());
            }
        }

        assertTrue(leaked.isEmpty(), "学生获得了非只读、非自助接口：" + leaked);
        // 三端共用接口：活动列表/详情/条件、活动类型 page/{id}、标签列表、成果列表、站内通知
        assertEquals(Set.of("ActivityController#page", "ActivityController#getDetail",
                        "ActivityController#getConditions", "ActivityTypeController#page",
                        "ActivityTypeController#getById", "TagController#list",
                        "TagController#categoryList",
                        "ActivityResultController#list",
                        "NoticeController#page", "NoticeController#unreadCount",
                        "NoticeController#markRead", "NoticeController#markAllRead"), studentEndpoints.stream()
                .filter(k -> EXPECTED.get(k).equals(Set.of(A, O, S)))
                .collect(java.util.stream.Collectors.toCollection(TreeSet::new)));
    }

    @Test
    void 负责人_不持有ADMIN专属接口() {
        // 审核、活动类型维护、组织/用户/角色管理、运维接口一律 ADMIN-only
        List<String> adminOnly = List.of(
                "ActivityController#audit",
                "ActivityTypeController#add", "ActivityTypeController#update", "ActivityTypeController#delete",
                "MajorController#list", "MajorController#add", "MajorController#update", "MajorController#delete",
                "GradeController#list", "GradeController#add", "GradeController#update", "GradeController#delete",
                "ClassController#list", "ClassController#add", "ClassController#update", "ClassController#delete",
                "StudentController#page", "StudentController#create", "StudentController#update",
                "StudentController#delete",
                "UserController#page", "UserController#create", "UserController#resetPassword",
                "UserController#assignRoles", "UserController#delete",
                "RoleController#list", "SystemController#dbCheck", "TagAdminController#review");

        for (String key : adminOnly) {
            Set<String> roles = EXPECTED.get(key);
            assertNotNull(roles, key + " 必须登记在冻结矩阵中");
            assertEquals(Set.of(A), roles, key + " 必须保持 ADMIN-only");
        }
    }

    @Test
    void 管理类学生相关接口_学生完全不可访问() {
        // 报名名单 / 签到 / 代签到 / 评价列表 / 成果照片管理：学生拿不到，
        // 归属校验另由活动维度的 Service 层负责
        for (String key : List.of("RegistrationController#page", "AttendanceController#page",
                "AttendanceController#stats", "AttendanceController#candidates",
                "AttendanceController#manualSignIn", "EvaluationController#page",
                "ActivityResultController#upload", "ActivityResultController#delete",
                "ActivityController#uploadPoster", "ActivityController#attachPoster",
                "ActivityController#removePoster", "ActivityController#deleteUnattachedPoster")) {
            Set<String> roles = EXPECTED.get(key);
            assertNotNull(roles, key + " 必须登记在冻结矩阵中");
            assertTrue(!roles.contains(S), key + " 不应放开给学生");
        }
    }

    @Test
    void AI活动策划_管理员与活动负责人可用_学生不可用() throws Exception {
        Method planner = null;
        for (Method m : AiGatewayController.class.getDeclaredMethods()) {
            if ("generateActivityPlan".equals(m.getName())) {
                planner = m;
                break;
            }
        }
        assertNotNull(planner, "AI 活动策划接口必须存在");
        RequiresRole annotation = planner.getAnnotation(RequiresRole.class);
        assertNotNull(annotation, "AI 活动策划接口必须声明角色");
        assertEquals(Set.of(A, O), Set.of(annotation.value()),
                "AI 活动策划应向 ADMIN 与 ACTIVITY_OWNER 开放");

        // 学生不能调用活动策划；未登录同样被拒绝
        setAuth(S);
        BusinessException denied = assertThrows(BusinessException.class,
                () -> roleCheckAspect.checkRole(annotation));
        assertEquals(ResultCode.FORBIDDEN.getCode(), denied.getCode());
        SecurityContextHolder.clearContext();
        BusinessException anonymous = assertThrows(BusinessException.class,
                () -> roleCheckAspect.checkRole(annotation));
        assertEquals(ResultCode.UNAUTHORIZED.getCode(), anonymous.getCode());

        // AI 连通性测试接口必须继续保持 ADMIN-only，不能随策划助手一并放开
        assertEquals(Set.of(A), EXPECTED.get("AiGatewayController#testGeneration"));
        assertEquals(Set.of(A), EXPECTED.get("AiGatewayController#testStructuredGeneration"));
    }

    @Test
    void 冻结矩阵_接口总数与角色分布符合预期() {
        assertEquals(139, EXPECTED.size(), "冻结矩阵条目数变化时必须同步更新本用例");
        long adminOnly = EXPECTED.values().stream().filter(r -> r.equals(Set.of(A))).count();
        long adminOwner = EXPECTED.values().stream().filter(r -> r.equals(Set.of(A, O))).count();
        long studentOnly = EXPECTED.values().stream().filter(r -> r.equals(Set.of(S))).count();
        long shared = EXPECTED.values().stream().filter(r -> r.equals(Set.of(A, O, S))).count();

        assertEquals(12, shared, "三端共用接口应为 12 个（含站内通知 4 个、标签分类字典 2 个）");
        assertTrue(studentOnly >= 15, "学生自助接口不应少于 15 个，实际 " + studentOnly);
        assertTrue(adminOnly >= 25, "ADMIN 专属接口不应少于 25 个，实际 " + adminOnly);
        assertTrue(adminOwner >= 8, "ADMIN+负责人接口不应少于 8 个，实际 " + adminOwner);
        assertEquals(EXPECTED.size(), adminOnly + adminOwner + studentOnly + shared,
                "冻结矩阵中存在未归类的角色组合");
    }
}
