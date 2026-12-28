package com.xingong.activitymanage.framework.config;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 旧静态文件路径访问边界：成果/海报不再通过 /files 直接提供，
 * 课表等私人文件即使知道文件名也不能读取内容。
 *
 * <p>测试文件写在 target 下的临时目录，不接触真实 upload 目录。</p>
 */
@SpringBootTest(properties = {
        "file.result-upload-dir=target/test-static-files/activity_result"
})
@AutoConfigureMockMvc
class StaticFileAccessTest {

    private static final Path ROOT = Paths.get("target/test-static-files");
    private static final byte[] IMAGE = new byte[]{(byte) 0x89, 'P', 'N', 'G'};
    private static final String SCHEDULE_SECRET = "SECRET_STUDENT_NAME_AND_ID";

    @Autowired
    private MockMvc mockMvc;

    @BeforeAll
    static void createFiles() throws Exception {
        Files.createDirectories(ROOT.resolve("activity_result"));
        Files.createDirectories(ROOT.resolve("schedule"));
        Files.write(ROOT.resolve("activity_result/pic.png"), IMAGE);
        Files.write(ROOT.resolve("schedule/schedule.html"),
                ("<html>" + SCHEDULE_SECRET + "</html>").getBytes(StandardCharsets.UTF_8));
    }

    @AfterAll
    static void cleanFiles() throws Exception {
        Files.deleteIfExists(ROOT.resolve("activity_result/pic.png"));
        Files.deleteIfExists(ROOT.resolve("schedule/schedule.html"));
        Files.deleteIfExists(ROOT.resolve("activity_result"));
        Files.deleteIfExists(ROOT.resolve("schedule"));
        Files.deleteIfExists(ROOT);
    }

    @Test
    void 匿名不能直接访问成果静态目录() throws Exception {
        String body = mockMvc.perform(get("/files/activity_result/pic.png"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(body.contains("PNG"), "旧静态路径不应直接返回图片内容");
        assertTrue(body.contains("\"code\":401") || body.contains("\"code\":403"),
                "旧静态路径应被认证/授权层拒绝，实际响应：" + body);
    }

    @Test
    void 匿名不能读取课表文件内容() throws Exception {
        String body = mockMvc.perform(get("/files/schedule/schedule.html"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(body.contains(SCHEDULE_SECRET), "课表文件内容不应被匿名读取");
        assertTrue(body.contains("\"code\":401"), "匿名访问应返回未认证业务码，实际响应：" + body);
    }
}
