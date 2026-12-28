package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.JwtUtils;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.framework.redis.RedisCache;
import com.xingong.activitymanage.system.entity.WechatBinding;
import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import com.xingong.activitymanage.system.mapper.WechatBindingMapper;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.WxAuthService;
import com.xingong.activitymanage.system.wechat.DevWxCodeResolver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 微信小程序登录身份体系测试（Phase 15）。
 *
 * <p>本用例走真实 HTTP（随机端口 + 完整 Security 过滤链），验证微信登录最终进入的是
 * <b>与用户名密码登录完全相同的</b> JWT + Redis LoginUser + Spring Security 认证链，
 * 并覆盖绑定关系的双向唯一约束、ADMIN 限制、退出登录失效等边界。</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WxAuthTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));
    private static final String PASSWORD = "wx123456";
    private static final String ADMIN_REJECT = "当前账号请使用 Web 管理端";
    private static final String NOT_BOUND = "该微信尚未绑定系统账号";
    private static final String BAD_CREDENTIAL = "用户名或密码错误";

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private AuthService authService;

    @Autowired
    private SysUserMapper sysUserMapper;

    @Autowired
    private SysRoleMapper sysRoleMapper;

    @Autowired
    private WechatBindingMapper wechatBindingMapper;

    private final List<Long> userIds = new ArrayList<>();

    // ---------- 夹具 ----------

    private Long createUser(String roleCode, int status) {
        int s = SEQ.incrementAndGet();
        String username = "p15wx" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,?)",
                username, passwordEncoder.encode(PASSWORD), "P15微信测试用户" + s, status);
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        jdbcTemplate.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", uid, roleId(roleCode));
        userIds.add(uid);
        return uid;
    }

    private Long roleId(String roleCode) {
        return jdbcTemplate.queryForObject("SELECT id FROM builtin_global_role WHERE role_code=?", Long.class, roleCode);
    }

    private String usernameOf(Long userId) {
        return jdbcTemplate.queryForObject("SELECT username FROM sys_user WHERE id=?", String.class, userId);
    }

    /** 直接写入绑定关系（用于模拟「角色变更后仍存在绑定」等场景） */
    private void insertBinding(Long userId, String openid) {
        jdbcTemplate.update("INSERT INTO sys_user_wechat(user_id, openid, bind_time) VALUES(?,?,NOW())",
                userId, openid);
    }

    private long bindingCount(Long userId) {
        Long n = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user_wechat WHERE user_id=?", Long.class, userId);
        return n == null ? 0L : n;
    }

    @AfterEach
    void cleanup() {
        for (Long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_user_wechat WHERE user_id=?", uid);
            jdbcTemplate.update("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=?", uid);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        userIds.clear();
    }

    // ---------- HTTP 辅助 ----------

    /** 一次 HTTP 调用的原始结果（后端 HTTP 恒 200，业务码在 body.code） */
    private record Resp(int status, Map<String, Object> body) {

        int code() {
            Object value = body.get("code");
            return value instanceof Number ? ((Number) value).intValue() : -1;
        }

        String message() {
            return (String) body.get("message");
        }

        String detail() {
            return String.valueOf(body);
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> data() {
            Object data = body.get("data");
            return data instanceof Map ? (Map<String, Object>) data : Map.of();
        }

        String token() {
            return (String) data().get("token");
        }
    }

    private Resp call(String method, String path, Map<String, Object> body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.set(Constants.TOKEN_HEADER, "Bearer " + token);
        }
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                "http://127.0.0.1:" + port + path, HttpMethod.valueOf(method),
                new HttpEntity<>(body, headers), new ParameterizedTypeReference<>() {
                });
        return new Resp(response.getStatusCode().value(), response.getBody());
    }

    private Resp post(String path, Map<String, Object> body) {
        return call("POST", path, body, null);
    }

    private Map<String, Object> wxLoginBody(String code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        return body;
    }

    private Map<String, Object> wxBindBody(String code, String username, String password) {
        Map<String, Object> body = wxLoginBody(code);
        body.put("username", username);
        body.put("password", password);
        return body;
    }

    private Map<String, Object> miniLoginBody(String code, String username, String password) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        if (code != null) {
            body.put("code", code);
        }
        return body;
    }

    // ---------- 1. wx-bind：参数与凭据 ----------

    @Test
    void 绑定_参数缺失_返回400且不落库() {
        Resp empty = post("/api/auth/wx-bind", Map.of());
        assertEquals(200, empty.status(), "后端 HTTP 状态码应恒为 200");
        assertEquals(400, empty.code());

        Resp noCode = post("/api/auth/wx-bind", wxBindBody("", "whoever", PASSWORD));
        assertEquals(400, noCode.code(), noCode.detail());

        Resp noUsername = post("/api/auth/wx-bind", wxBindBody("c1", "", PASSWORD));
        assertEquals(400, noUsername.code(), noUsername.detail());

        Resp noPassword = post("/api/auth/wx-bind", wxBindBody("c1", "whoever", ""));
        assertEquals(400, noPassword.code(), noPassword.detail());
    }

    @Test
    void 绑定_用户名不存在_拒绝() {
        Resp resp = post("/api/auth/wx-bind", wxBindBody("c-nouser", "p15_no_such_user", PASSWORD));
        assertEquals(600, resp.code());
        assertEquals(BAD_CREDENTIAL, resp.message(), "不得泄露账号是否存在");
    }

    @Test
    void 绑定_密码错误_拒绝() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/wx-bind", wxBindBody("c-badpwd", usernameOf(uid), "wrong-password"));
        assertEquals(600, resp.code());
        assertEquals(BAD_CREDENTIAL, resp.message());
        assertEquals(0L, bindingCount(uid), "密码错误不得写入绑定关系");
    }

    @Test
    void 绑定_禁用账号_拒绝() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_DISABLED);
        Resp resp = post("/api/auth/wx-bind", wxBindBody("c-disabled", usernameOf(uid), PASSWORD));
        assertEquals(600, resp.code());
        assertEquals("账号已被禁用", resp.message());
        assertEquals(0L, bindingCount(uid));
    }

    // ---------- 2. wx-bind：正常与唯一约束 ----------

    @Test
    void 绑定_正常_返回token并写入绑定关系() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/wx-bind", wxBindBody("c-ok", usernameOf(uid), PASSWORD));

        assertEquals(200, resp.code(), resp.detail());
        assertNotNull(resp.token());

        String openid = jdbcTemplate.queryForObject(
                "SELECT openid FROM sys_user_wechat WHERE user_id=?", String.class, uid);
        assertEquals(DevWxCodeResolver.DEV_OPENID_PREFIX + "c-ok", openid,
                "开发环境 openid 必须带 dev: 前缀，避免与真实微信身份混淆");
        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT last_login_time FROM sys_user_wechat WHERE user_id=?", Object.class, uid),
                "绑定成功后应记录 last_login_time");
    }

    @Test
    void 绑定_同一微信二次绑定_拒绝() {
        Long first = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        Long second = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);

        assertEquals(200, post("/api/auth/wx-bind", wxBindBody("c-dup-wx", usernameOf(first), PASSWORD)).code());

        Resp again = post("/api/auth/wx-bind", wxBindBody("c-dup-wx", usernameOf(second), PASSWORD));
        assertEquals(600, again.code());
        assertEquals("该微信已绑定其他系统账号", again.message());
        assertEquals(0L, bindingCount(second), "第二个账号不得被绑定");
    }

    @Test
    void 绑定_账号已绑定真实微信_拒绝() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        insertBinding(uid, "wx_real_openid_existing");

        Resp again = post("/api/auth/wx-bind", wxBindBody("c-wx-2", usernameOf(uid), PASSWORD));
        assertEquals(600, again.code());
        assertEquals("该账号已绑定其他微信", again.message());
        assertEquals(1L, bindingCount(uid), "一个系统账号只能有一条绑定关系");
        assertEquals("wx_real_openid_existing", jdbcTemplate.queryForObject(
                "SELECT openid FROM sys_user_wechat WHERE user_id=?", String.class, uid),
                "真实微信绑定不得被静默替换");
    }

    @Test
    void 绑定_开发期遗留绑定_原地替换且不新增记录() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        assertEquals(200, post("/api/auth/wx-bind", wxBindBody("c-dev-old", usernameOf(uid), PASSWORD)).code());

        Long bindingId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user_wechat WHERE user_id=?", Long.class, uid);

        // 开发解析器下每次 wx.login() 的 code 都不同，再次绑定同一账号必须成功
        Resp again = post("/api/auth/wx-bind", wxBindBody("c-dev-new", usernameOf(uid), PASSWORD));
        assertEquals(200, again.code(), again.detail());
        assertNotNull(again.token());

        assertEquals(1L, bindingCount(uid), "换绑不得新增第二条绑定记录");
        assertEquals(bindingId, jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user_wechat WHERE user_id=?", Long.class, uid),
                "换绑必须复用原有记录，不删除、不重建");
        assertEquals(DevWxCodeResolver.DEV_OPENID_PREFIX + "c-dev-new", jdbcTemplate.queryForObject(
                "SELECT openid FROM sys_user_wechat WHERE user_id=?", String.class, uid));
    }

    @Test
    void 绑定_开发期遗留绑定_可用真实微信身份迁移() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        insertBinding(uid, DevWxCodeResolver.DEV_OPENID_PREFIX + "c-legacy");

        // 模拟已切换到真实解析器：同一账号重新走一次绑定流程
        WxAuthService realResolverService = new WxAuthServiceImpl(
                code -> "oReal_" + code,
                wechatBindingMapper, sysUserMapper, sysRoleMapper, passwordEncoder, authService);

        String token = realResolverService.bind("c-real", usernameOf(uid), PASSWORD);
        assertNotNull(token);
        assertEquals(1L, bindingCount(uid));
        assertEquals("oReal_c-real", jdbcTemplate.queryForObject(
                "SELECT openid FROM sys_user_wechat WHERE user_id=?", String.class, uid),
                "dev: 遗留绑定迁移为真实 openid 后，后续登录才能按稳定身份命中");
    }

    // ---------- 3. wx-bind / wx-login：ADMIN 限制 ----------

    @Test
    void 绑定_ADMIN账号_拒绝且不落库() {
        Long adminId = createUser(Constants.ROLE_ADMIN, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/wx-bind", wxBindBody("c-admin", usernameOf(adminId), PASSWORD));

        assertEquals(600, resp.code());
        assertEquals(ADMIN_REJECT, resp.message());
        assertEquals(0L, bindingCount(adminId), "ADMIN 不得在小程序侧建立绑定");
    }

    @Test
    void 登录_绑定后角色变为ADMIN_仍被拒绝() {
        Long adminId = createUser(Constants.ROLE_ADMIN, Constants.USER_STATUS_ENABLED);
        // 模拟「绑定发生时是学生，之后被授予 ADMIN」的历史绑定
        insertBinding(adminId, DevWxCodeResolver.DEV_OPENID_PREFIX + "c-late-admin");

        Resp resp = post("/api/auth/wx-login", wxLoginBody("c-late-admin"));
        assertEquals(600, resp.code());
        assertEquals(ADMIN_REJECT, resp.message(), "每次登录都必须重新按角色判定，不能只看绑定关系");
    }

    @Test
    void 登录_ADMIN仍可使用用户名密码登录Web端() {
        Long adminId = createUser(Constants.ROLE_ADMIN, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/login",
                Map.of("username", usernameOf(adminId), "password", PASSWORD));
        assertEquals(200, resp.code(), "小程序限制不得影响 Web 管理端登录");
        assertNotNull(resp.token());
    }

    // ---------- 4. wx-login ----------

    @Test
    void 登录_未绑定微信_返回600() {
        Resp resp = post("/api/auth/wx-login", wxLoginBody("c-never-bound"));
        assertEquals(200, resp.status(), "后端 HTTP 状态码应恒为 200");
        assertEquals(600, resp.code());
        assertEquals(NOT_BOUND, resp.message());
    }

    @Test
    void 登录_缺少code_返回400() {
        Resp resp = post("/api/auth/wx-login", Map.of());
        assertEquals(400, resp.code());
    }

    @Test
    void 登录_禁用账号_拒绝() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        insertBinding(uid, DevWxCodeResolver.DEV_OPENID_PREFIX + "c-banned");
        jdbcTemplate.update("UPDATE sys_user SET status=0 WHERE id=?", uid);

        Resp resp = post("/api/auth/wx-login", wxLoginBody("c-banned"));
        assertEquals(600, resp.code());
        assertEquals("账号已被禁用", resp.message());
    }

    // ---------- 4b. 小程序账号密码登录（主登录方式） ----------

    /** 只建 sys_user、不分配任何角色的账号（用于验证小程序访问权限） */
    private Long createUserWithoutRole() {
        int s = SEQ.incrementAndGet();
        String username = "p15role" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,?)",
                username, passwordEncoder.encode(PASSWORD), "P15无角色用户" + s, Constants.USER_STATUS_ENABLED);
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    @Test
    void 小程序登录_首次自动绑定_之后换code登录不重复绑定() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);

        Resp first = post("/api/auth/mini-login",
                miniLoginBody("mini-code-1", usernameOf(uid), PASSWORD));
        assertEquals(200, first.code(), first.detail());
        assertNotNull(first.token());
        assertEquals("CREATED", first.data().get("bindingStatus"));
        assertEquals(1L, bindingCount(uid), "首次登录应完成一次微信绑定");

        String openidAfterFirst = jdbcTemplate.queryForObject(
                "SELECT openid FROM sys_user_wechat WHERE user_id=?", String.class, uid);

        // 模拟重新打开开发者工具 / 清除缓存：code 必然不同
        Resp second = post("/api/auth/mini-login",
                miniLoginBody("mini-code-2", usernameOf(uid), PASSWORD));
        assertEquals(200, second.code(), second.detail());
        assertNotNull(second.token());
        assertEquals("BOUND", second.data().get("bindingStatus"), "已有绑定时不得再次进入绑定流程");
        assertEquals(1L, bindingCount(uid), "不得重复创建绑定记录");
        assertEquals(openidAfterFirst, jdbcTemplate.queryForObject(
                "SELECT openid FROM sys_user_wechat WHERE user_id=?", String.class, uid),
                "后续登录不得因 code 变化而改写绑定");

        Resp info = call("GET", "/api/auth/info", null, second.token());
        assertEquals(200, info.code());
        assertEquals(uid.intValue(), ((Number) info.data().get("userId")).intValue(),
                "必须使用原学生账号身份");
        assertEquals(List.of(Constants.ROLE_STUDENT), info.data().get("roles"));
    }

    @Test
    void 小程序登录_密码错误_拒绝且不绑定() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/mini-login",
                miniLoginBody("mini-bad", usernameOf(uid), "wrong-password"));

        assertEquals(600, resp.code());
        assertEquals(BAD_CREDENTIAL, resp.message());
        assertEquals(0L, bindingCount(uid), "登录失败不得写入绑定关系");
    }

    @Test
    void 小程序登录_禁用账号_拒绝() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_DISABLED);
        Resp resp = post("/api/auth/mini-login",
                miniLoginBody("mini-disabled", usernameOf(uid), PASSWORD));

        assertEquals(600, resp.code());
        assertEquals("账号已被禁用", resp.message());
        assertEquals(0L, bindingCount(uid));
    }

    @Test
    void 小程序登录_ADMIN账号_拒绝() {
        Long adminId = createUser(Constants.ROLE_ADMIN, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/mini-login",
                miniLoginBody("mini-admin", usernameOf(adminId), PASSWORD));

        assertEquals(600, resp.code());
        assertEquals(ADMIN_REJECT, resp.message());
        assertEquals(0L, bindingCount(adminId));
    }

    @Test
    void 小程序登录_无学生或负责人角色_拒绝() {
        Long uid = createUserWithoutRole();
        Resp resp = post("/api/auth/mini-login",
                miniLoginBody("mini-roleless", usernameOf(uid), PASSWORD));

        assertEquals(600, resp.code());
        assertEquals("当前账号没有小程序访问权限", resp.message());
        assertEquals(0L, bindingCount(uid));
    }

    @Test
    void 小程序登录_微信已绑定其他账号_登录成功且不重复绑定() {
        Long other = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        insertBinding(other, DevWxCodeResolver.DEV_OPENID_PREFIX + "mini-taken");

        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/mini-login",
                miniLoginBody("mini-taken", usernameOf(uid), PASSWORD));

        assertEquals(200, resp.code(), resp.detail());
        assertNotNull(resp.token(), "微信归属冲突不得阻断账号密码登录");
        assertEquals("CONFLICT", resp.data().get("bindingStatus"));
        assertEquals(0L, bindingCount(uid), "不得占用其他账号的微信绑定");
    }

    @Test
    void 小程序登录_未提供code_仍可登录且不建立绑定() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/mini-login",
                miniLoginBody(null, usernameOf(uid), PASSWORD));

        assertEquals(200, resp.code(), resp.detail());
        assertNotNull(resp.token());
        assertEquals("SKIPPED", resp.data().get("bindingStatus"));
        assertEquals(0L, bindingCount(uid));
    }

    @Test
    void 小程序登录_OWNER角色_可正常登录() {
        Long ownerId = createUser(Constants.ROLE_ACTIVITY_OWNER, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/mini-login",
                miniLoginBody("mini-owner", usernameOf(ownerId), PASSWORD));
        assertEquals(200, resp.code(), resp.detail());

        Resp info = call("GET", "/api/auth/info", null, resp.token());
        assertEquals(List.of(Constants.ROLE_ACTIVITY_OWNER), info.data().get("roles"));
    }

    // ---------- 5. 登录态与既有认证链一致 ----------

    @Test
    void 登录_正常_返回JWT且authInfo返回正确用户与角色() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        String code = "c-login-ok";
        assertEquals(200, post("/api/auth/wx-bind", wxBindBody(code, usernameOf(uid), PASSWORD)).code());

        Resp login = post("/api/auth/wx-login", wxLoginBody(code));
        assertEquals(200, login.code(), login.detail());
        String token = login.token();
        assertNotNull(token);

        // 用微信登录拿到的 token 访问既有接口，必须得到正确的用户信息
        Resp info = call("GET", "/api/auth/info", null, token);
        assertEquals(200, info.code(), info.detail());
        Map<String, Object> data = info.data();
        assertEquals(uid.intValue(), ((Number) data.get("userId")).intValue());
        assertEquals(usernameOf(uid), data.get("username"));
        assertEquals(List.of(Constants.ROLE_STUDENT), data.get("roles"), "角色来源必须是 Redis LoginUser");

        assertNotNull(jdbcTemplate.queryForObject(
                "SELECT last_login_time FROM sys_user_wechat WHERE user_id=?", Object.class, uid),
                "微信登录成功应更新 last_login_time");
    }

    @Test
    void 登录_OWNER角色_可正常登录并拿到OWNER角色() {
        Long ownerId = createUser(Constants.ROLE_ACTIVITY_OWNER, Constants.USER_STATUS_ENABLED);
        String code = "c-owner";
        assertEquals(200, post("/api/auth/wx-bind", wxBindBody(code, usernameOf(ownerId), PASSWORD)).code());

        Resp login = post("/api/auth/wx-login", wxLoginBody(code));
        assertEquals(200, login.code(), login.detail());

        Resp info = call("GET", "/api/auth/info", null, login.token());
        Map<String, Object> data = info.data();
        assertEquals(List.of(Constants.ROLE_ACTIVITY_OWNER), data.get("roles"));
    }

    @Test
    void 登录_Redis中存在LoginUser且JWT中不含roles() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        String code = "c-redis";
        assertEquals(200, post("/api/auth/wx-bind", wxBindBody(code, usernameOf(uid), PASSWORD)).code());
        String token = post("/api/auth/wx-login", wxLoginBody(code)).token();
        assertNotNull(token);

        // 微信登录必须写入与用户名密码登录相同的 Redis 登录态 key 结构
        String key = Constants.LOGIN_TOKEN_KEY + jwtUtils.getUserId(token) + ":" + jwtUtils.getUuid(token);
        LoginUser loginUser = redisCache.getObject(key, LoginUser.class);
        assertNotNull(loginUser, "微信登录必须写入 Redis LoginUser：" + key);
        assertEquals(uid, loginUser.getUserId());
        assertEquals(usernameOf(uid), loginUser.getUsername());
        assertEquals(List.of(Constants.ROLE_STUDENT), loginUser.getRoles());
        assertNotNull(loginUser.getToken());
        assertTrue(loginUser.getExpireTime() > System.currentTimeMillis(), "登录态必须设置有效期");

        // 岗位约束：roles 不得放进 JWT，角色只能来自 Redis
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);
        assertTrue(!payload.contains("roles"), "JWT 中不得携带 roles：" + payload);
    }

    @Test
    void 退出登录后_微信token立即失效() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        String code = "c-logout";
        assertEquals(200, post("/api/auth/wx-bind", wxBindBody(code, usernameOf(uid), PASSWORD)).code());
        String token = post("/api/auth/wx-login", wxLoginBody(code)).token();
        assertNotNull(token);
        assertEquals(200, call("GET", "/api/auth/info", null, token).code());

        Resp logout = call("POST", "/api/auth/logout", null, token);
        assertEquals(200, logout.code(), logout.detail());

        Resp after = call("GET", "/api/auth/info", null, token);
        assertEquals(401, after.code(), "退出登录后微信 token 必须失效：" + after.detail());
    }

    // ---------- 6. 并发绑定：唯一约束兜底 ----------

    @Test
    void 并发绑定_唯一冲突转为业务错误而非500() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        Long otherId = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);

        // 桩 Mapper：预检放行（模拟「另一个并发请求此刻尚未提交」），
        // 在真正 insert 之前抢先插入同 openid 的记录，必然触发 UNIQUE(openid) 冲突
        WechatBindingMapper racing = new WechatBindingMapper() {
            @Override
            public WechatBinding selectByOpenid(String openid) {
                return null;
            }

            @Override
            public WechatBinding selectByUserId(Long userId) {
                return null;
            }

            @Override
            public int insert(WechatBinding binding) {
                jdbcTemplate.update(
                        "INSERT INTO sys_user_wechat(user_id, openid, bind_time) VALUES(?,?,NOW())",
                        otherId, binding.getOpenid());
                return wechatBindingMapper.insert(binding);
            }

            @Override
            public int updateLastLoginTime(Long userId) {
                return wechatBindingMapper.updateLastLoginTime(userId);
            }

            @Override
            public int replaceDevOpenid(Long id, String openid) {
                return wechatBindingMapper.replaceDevOpenid(id, openid);
            }
        };

        WxAuthService racingService = new WxAuthServiceImpl(
                code -> DevWxCodeResolver.DEV_OPENID_PREFIX + code,
                racing, sysUserMapper, sysRoleMapper, passwordEncoder, authService);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> racingService.bind("c-race", usernameOf(uid), PASSWORD));
        assertEquals(600, ex.getCode(), "唯一约束冲突必须转为 600 业务错误，而不是 500");
        assertEquals("该微信或该账号已被绑定，请刷新后重试", ex.getMessage());
        assertEquals(0L, bindingCount(uid), "并发失败的请求不得留下绑定记录");
    }

    // ---------- 7. 原用户名密码登录未受影响 ----------

    @Test
    void 用户名密码登录_链路完全不变() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        String username = usernameOf(uid);

        Resp login = post("/api/auth/login", Map.of("username", username, "password", PASSWORD));
        assertEquals(200, login.code(), login.detail());
        String token = login.token();
        assertNotNull(token);

        Resp info = call("GET", "/api/auth/info", null, token);
        assertEquals(200, info.code());
        Map<String, Object> data = info.data();
        assertEquals(uid.intValue(), ((Number) data.get("userId")).intValue());
        assertEquals(List.of(Constants.ROLE_STUDENT), data.get("roles"));

        // 两条入口签发的登录态结构一致（同一套 issueToken）
        LoginUser webLoginUser = redisCache.getObject(
                Constants.LOGIN_TOKEN_KEY + jwtUtils.getUserId(token) + ":" + jwtUtils.getUuid(token),
                LoginUser.class);
        assertNotNull(webLoginUser);
        assertEquals(uid, webLoginUser.getUserId());

        assertEquals(200, call("POST", "/api/auth/logout", null, token).code());
        assertEquals(401, call("GET", "/api/auth/info", null, token).code());
    }

    @Test
    void 用户名密码登录_密码错误仍被拒绝() {
        Long uid = createUser(Constants.ROLE_STUDENT, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/login", Map.of("username", usernameOf(uid), "password", "wrong"));
        assertEquals(600, resp.code());
        assertEquals(BAD_CREDENTIAL, resp.message());
    }

    @Test
    void 用户名密码登录_ADMIN仍可登录Web端() {
        Long adminId = createUser(Constants.ROLE_ADMIN, Constants.USER_STATUS_ENABLED);
        Resp resp = post("/api/auth/login", Map.of("username", usernameOf(adminId), "password", PASSWORD));
        assertEquals(200, resp.code(), resp.detail());
        assertNotNull(resp.token());
    }
}
