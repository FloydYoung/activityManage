package com.xingong.activitymanage.notice.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.notice.dto.NoticeQuery;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.notice.vo.NoticeVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 站内通知：接收人隔离、未读数、已读校验。
 */
@SpringBootTest
class NoticeServiceTest {

    private static final AtomicInteger SEQ = new AtomicInteger((int) (System.currentTimeMillis() % 1_000_000));

    @Autowired
    private NoticeService noticeService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();

    private long createUser() {
        int s = SEQ.incrementAndGet();
        String username = "p18notice" + s;
        jdbcTemplate.update("INSERT INTO sys_user(username, password, real_name, status) VALUES(?,?,?,1)",
                username, "x", "P18通知测试用户");
        Long uid = jdbcTemplate.queryForObject("SELECT id FROM sys_user WHERE username=?", Long.class, username);
        userIds.add(uid);
        return uid;
    }

    private long insertNotice(long userId, String title, int readStatus) {
        jdbcTemplate.update(
                "INSERT INTO sys_notice(user_id, notice_type, title, content, biz_type, biz_id, read_status) "
                        + "VALUES(?,?,?,?,?,?,?)",
                userId, "ACTIVITY_APPROVED", title, "内容-" + title, "ACTIVITY", 1L, readStatus);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM sys_notice WHERE user_id=? AND title=?", Long.class, userId, title);
    }

    private void setAuth(long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("p18notice");
        loginUser.setRoles(List.of("STUDENT"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    @AfterEach
    void cleanup() {
        for (long uid : userIds) {
            jdbcTemplate.update("DELETE FROM sys_notice WHERE user_id=?", uid);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id=?", uid);
        }
        userIds.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void 分页_只返回当前用户的通知() {
        long me = createUser();
        long other = createUser();
        insertNotice(me, "我的通知1", 0);
        insertNotice(me, "我的通知2", 1);
        insertNotice(other, "别人的通知", 0);

        setAuth(me);
        NoticeQuery query = new NoticeQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        PageResult<NoticeVO> page = noticeService.page(query);

        assertEquals(2, page.getTotal());
        assertEquals(2, page.getRows().size());
        assertTrue(page.getRows().stream().allMatch(n -> n.getTitle().startsWith("我的通知")));
    }

    @Test
    void 分页_按已读状态过滤() {
        long me = createUser();
        insertNotice(me, "未读A", 0);
        insertNotice(me, "未读B", 0);
        insertNotice(me, "已读C", 1);

        setAuth(me);
        NoticeQuery unread = new NoticeQuery();
        unread.setReadStatus(0);
        assertEquals(2, noticeService.page(unread).getTotal());

        NoticeQuery read = new NoticeQuery();
        read.setReadStatus(1);
        assertEquals(1, noticeService.page(read).getTotal());
    }

    @Test
    void 未读数_与标记全部已读() {
        long me = createUser();
        insertNotice(me, "未读1", 0);
        insertNotice(me, "未读2", 0);
        insertNotice(me, "已读3", 1);

        setAuth(me);
        assertEquals(2L, noticeService.unreadCount());

        noticeService.markAllRead();
        assertEquals(0L, noticeService.unreadCount());
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND read_status=1", Integer.class, me));
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=? AND title LIKE '未读%' AND read_time IS NOT NULL",
                Integer.class, me), "标记全部已读时应写入已读时间");
    }

    @Test
    void 标记已读_只能操作自己的通知() {
        long me = createUser();
        long other = createUser();
        long mine = insertNotice(me, "我的通知", 0);
        long others = insertNotice(other, "别人的通知", 0);

        setAuth(me);
        noticeService.markRead(mine);
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT read_status FROM sys_notice WHERE id=?", Integer.class, mine));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> noticeService.markRead(others));
        assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT read_status FROM sys_notice WHERE id=?", Integer.class, others),
                "越权标记不得修改他人通知");
    }

    @Test
    void 标记已读_通知不存在返回404() {
        long me = createUser();
        setAuth(me);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> noticeService.markRead(999_999_999L));
        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
    }

    // ---------- 正文长度保护：验证统一通知入口实际生效 ----------

    @Test
    void 正常长度正文_按原样写入() {
        long me = createUser();
        String content = "活动《测试活动》已取消，原因：场地调整。ABC-123";
        noticeService.sendAfterCommit(me, "ACTIVITY_CANCELLED", "长度测试-正常", content, "ACTIVITY", 1L);

        assertEquals(content, noticeContent(me));
        assertEquals(content.codePointCount(0, content.length()), noticeCharLength(me));
    }

    @Test
    void 恰好990个Unicode字符_不截断() {
        long me = createUser();
        String content = "😀".repeat(990);
        noticeService.sendAfterCommit(me, "ACTIVITY_CANCELLED", "长度测试-边界", content, "ACTIVITY", 1L);

        String stored = noticeContent(me);
        assertEquals(content, stored);
        assertEquals(990, noticeCharLength(me));
        assertFalse(stored.endsWith("…"), "恰好达到保护上限时不得截断");
    }

    @Test
    void 超过990个Unicode字符_截断到990且不切断代理对() {
        long me = createUser();
        String content = repeatCodePoints("中文abc123😀", 1200);
        noticeService.sendAfterCommit(me, "ACTIVITY_CANCELLED", "长度测试-截断", content, "ACTIVITY", 1L);

        String stored = noticeContent(me);
        assertEquals(990, stored.codePointCount(0, stored.length()));
        assertEquals(990, noticeCharLength(me));
        assertEquals(firstCodePoints(content, 989) + "…", stored,
                "应保留正文开头并在安全边界截断");
        assertWellFormedUnicode(stored);
    }

    @Test
    void 超过数据库字段1000字符_仍成功写入且不超过字段约束() {
        long me = createUser();
        String content = "超长😀abc中文".repeat(300);
        noticeService.sendAfterCommit(me, "ACTIVITY_CANCELLED", "长度测试-超字段", content, "ACTIVITY", 1L);

        String stored = noticeContent(me);
        assertEquals(990, stored.codePointCount(0, stored.length()));
        assertEquals(990, noticeCharLength(me),
                "写入长度必须不超过 sys_notice.content 的 1000 字符约束");
        assertTrue(stored.endsWith("…"));
        assertWellFormedUnicode(stored);
    }

    @Test
    void 空正文_保持空字符串写入() {
        long me = createUser();
        noticeService.sendAfterCommit(me, "ACTIVITY_CANCELLED", "长度测试-空", "", "ACTIVITY", 1L);

        assertEquals("", noticeContent(me));
        assertEquals(0, noticeCharLength(me));
    }

    @Test
    void null正文_不改变现有参数语义且写入失败不影响调用方() {
        long me = createUser();
        assertDoesNotThrow(() -> noticeService.sendAfterCommit(
                me, "ACTIVITY_CANCELLED", "长度测试-null", null, "ACTIVITY", 1L));
        assertEquals(0L, noticeTotal(me),
                "null 正文仍按现有 NOT NULL 约束拒绝写入，长度保护不得改变该语义");
    }

    @Test
    void 接收人不存在_真实外键失败不向业务调用方抛出() {
        long missingUserId = 999_999_999L;
        assertDoesNotThrow(() -> noticeService.sendAfterCommit(
                missingUserId, "ACTIVITY_CANCELLED", "长度测试-外键失败", "正常正文", "ACTIVITY", 1L));
        assertEquals(0L, noticeTotal(missingUserId), "外键失败的通知不得写入");
    }

    private String noticeContent(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT content FROM sys_notice WHERE user_id=? ORDER BY id DESC LIMIT 1",
                String.class, userId);
    }

    private int noticeCharLength(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT CHAR_LENGTH(content) FROM sys_notice WHERE user_id=? ORDER BY id DESC LIMIT 1",
                Integer.class, userId);
    }

    private long noticeTotal(long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_notice WHERE user_id=?", Long.class, userId);
    }

    private String repeatCodePoints(String unit, int minCodePoints) {
        StringBuilder sb = new StringBuilder();
        while (sb.codePointCount(0, sb.length()) < minCodePoints) {
            sb.append(unit);
        }
        return sb.toString();
    }

    private String firstCodePoints(String value, int count) {
        int end = value.offsetByCodePoints(0, count);
        return value.substring(0, end);
    }

    private void assertWellFormedUnicode(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isHighSurrogate(c)) {
                assertTrue(i + 1 < value.length() && Character.isLowSurrogate(value.charAt(i + 1)),
                        "高位代理后必须紧跟低位代理");
                i++;
            } else {
                assertFalse(Character.isLowSurrogate(c), "不得出现孤立的低位代理");
            }
        }
    }
}
