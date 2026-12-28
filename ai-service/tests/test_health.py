from fastapi.testclient import TestClient

from app.core.config import clear_settings_cache
from app.main import app


def teardown_function():
    clear_settings_cache()


def test_health_does_not_require_api_key(monkeypatch):
    monkeypatch.delenv("DASHSCOPE_API_KEY", raising=False)
    monkeypatch.delenv("DASHSCOPE_BASE_URL", raising=False)
    clear_settings_cache()
    client = TestClient(app)
    response = client.get("/api/v1/ai/health")
    assert response.status_code == 200
    body = response.json()
    assert body["service"]
    assert body["status"] == "UP"
    assert body["model"]
    assert body["api_key_configured"] is False
    assert body["base_url_configured"] is False


def test_health_reports_configured_key_without_calling_model(monkeypatch):
    monkeypatch.setenv("DASHSCOPE_API_KEY", "test-key")
    monkeypatch.setenv("DASHSCOPE_BASE_URL", "https://example.cn-beijing.aliyuncs.com/compatible-mode/v1")
    clear_settings_cache()
    client = TestClient(app)
    response = client.get("/api/v1/ai/health")
    assert response.status_code == 200
    assert response.json()["api_key_configured"] is True
