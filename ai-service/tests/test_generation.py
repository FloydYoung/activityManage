from fastapi.testclient import TestClient

from app.api.deps import get_llm_service
from app.core.config import Settings, clear_settings_cache
from app.core.errors import AIError
from app.main import app
from app.schemas.generation import ActivityPlan


class FakeService:
    def __init__(self):
        self.settings = Settings(qwen_model="qwen3.8-max")

    def generate_text(self, prompt):
        return "模型测试回复：" + prompt, 12

    def generate_structured(self, topic):
        return ActivityPlan(
            activity_name="测试活动",
            activity_goal="验证结构化输出",
            activity_description=topic,
            activity_process=["环节一", "环节二"],
        ), 34


def _client_with_fake(fake):
    app.dependency_overrides[get_llm_service] = lambda: fake
    return TestClient(app)


def teardown_function():
    app.dependency_overrides.clear()
    clear_settings_cache()


def test_text_generation_endpoint():
    client = _client_with_fake(FakeService())
    response = client.post("/api/v1/ai/test-generation", json={"prompt": "介绍你自己"})
    assert response.status_code == 200
    body = response.json()
    assert body["success"] is True
    assert body["model"] == "qwen3.8-max"
    assert "介绍你自己" in body["content"]
    assert body["duration_ms"] == 12


def test_structured_generation_endpoint():
    client = _client_with_fake(FakeService())
    response = client.post(
        "/api/v1/ai/test-structured-generation",
        json={"topic": "大学生网络安全知识宣传活动"},
    )
    assert response.status_code == 200
    body = response.json()
    assert body["success"] is True
    assert body["content"]["activity_name"] == "测试活动"
    assert body["content"]["activity_process"] == ["环节一", "环节二"]
    assert body["duration_ms"] == 34


def test_ai_error_has_unified_structure():
    class ErrorService(FakeService):
        def generate_text(self, prompt):
            raise AIError("configuration_error", "未配置 DASHSCOPE_API_KEY", 503, 5)

    client = _client_with_fake(ErrorService())
    response = client.post("/api/v1/ai/test-generation", json={"prompt": "hello"})
    assert response.status_code == 503
    body = response.json()
    assert body["success"] is False
    assert body["error"]["code"] == "configuration_error"
    assert "DASHSCOPE_API_KEY" in body["error"]["message"]
    assert body["duration_ms"] == 5


def test_missing_api_key_returns_configuration_error_without_network(monkeypatch):
    monkeypatch.delenv("DASHSCOPE_API_KEY", raising=False)
    monkeypatch.delenv("DASHSCOPE_BASE_URL", raising=False)
    clear_settings_cache()
    client = TestClient(app)
    response = client.post("/api/v1/ai/test-generation", json={"prompt": "hello"})
    assert response.status_code == 503
    assert response.json()["error"]["code"] == "configuration_error"


def test_service_token_is_optional_and_enforced_when_configured(monkeypatch):
    monkeypatch.setenv("AI_SERVICE_TOKEN", "service-token-for-test")
    clear_settings_cache()
    client = _client_with_fake(FakeService())
    missing = client.post("/api/v1/ai/test-generation", json={"prompt": "hello"})
    assert missing.status_code == 401
    assert missing.json()["error"]["code"] == "unauthorized"
    ok = client.post(
        "/api/v1/ai/test-generation",
        json={"prompt": "hello"},
        headers={"X-AI-Service-Token": "service-token-for-test"},
    )
    assert ok.status_code == 200


def test_blank_prompt_is_rejected_by_validation():
    client = _client_with_fake(FakeService())
    response = client.post("/api/v1/ai/test-generation", json={"prompt": ""})
    assert response.status_code == 422
    assert response.json()["error"]["code"] == "validation_error"
