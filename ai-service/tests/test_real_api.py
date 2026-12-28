"""真实百炼 API 测试。

默认跳过。必须显式设置 RUN_REAL_AI_TEST=1，且配置真实北京地域 Key/Base URL 后才执行，
避免每次 pytest 都消耗额度或被误认为 Mock 测试。
"""

import os

import pytest

from app.core.config import get_settings
from app.services.llm_service import LLMService

settings = get_settings()
REAL_ENABLED = (
    os.getenv("RUN_REAL_AI_TEST") == "1"
    and settings.api_key_configured
    and settings.base_url_configured
)

pytestmark = pytest.mark.skipif(
    not REAL_ENABLED,
    reason="未设置 RUN_REAL_AI_TEST=1 或未配置真实 DASHSCOPE_API_KEY / DASHSCOPE_BASE_URL",
)


def test_real_qwen_text_generation():
    service = LLMService(settings)
    content, duration = service.generate_text("请用一句中文介绍你自己。")
    assert content
    assert duration >= 0


def test_real_qwen_structured_generation():
    service = LLMService(settings)
    plan, duration = service.generate_structured("大学生网络安全知识宣传活动")
    assert plan.activity_name
    assert plan.activity_goal
    assert plan.activity_description
    assert plan.activity_process
    assert duration >= 0
