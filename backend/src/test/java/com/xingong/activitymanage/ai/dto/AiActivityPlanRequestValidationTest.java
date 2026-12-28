package com.xingong.activitymanage.ai.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI 活动策划请求参数校验（不访问 AI 服务）。
 */
class AiActivityPlanRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private AiActivityPlanRequest valid() {
        AiActivityPlanRequest request = new AiActivityPlanRequest();
        request.setTopic("大学生网络安全知识宣传");
        request.setActivityType("学术讲座");
        request.setGoal("提高网络安全意识");
        request.setTargetAudience("大一大二学生");
        request.setExpectedParticipants(100);
        request.setSchedule("11月28日下午");
        request.setLocation("8号楼报告厅");
        request.setBudget("不超过2000元");
        request.setAdditionalRequirements("需要互动问答");
        return request;
    }

    @Test
    void 正常输入和特殊字符通过校验() {
        AiActivityPlanRequest request = valid();
        request.setTopic("网络安全 & 反诈 <宣传>");
        request.setAdditionalRequirements("包含引号\"测试\"、换行\n和 & 符号");
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void 缺失必填项被拒绝() {
        AiActivityPlanRequest request = valid();
        request.setTopic("");
        request.setActivityType(null);
        request.setGoal(" ");
        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void 超长输入被拒绝() {
        AiActivityPlanRequest request = valid();
        request.setTopic("主".repeat(501));
        request.setGoal("目".repeat(1001));
        request.setAdditionalRequirements("补".repeat(2001));
        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void 非法人数被拒绝() {
        AiActivityPlanRequest request = valid();
        request.setExpectedParticipants(0);
        assertFalse(validator.validate(request).isEmpty());
        request.setExpectedParticipants(100001);
        assertFalse(validator.validate(request).isEmpty());
    }
}
