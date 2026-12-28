import json

from fastapi.testclient import TestClient

from app.api.deps import get_llm_service
from app.core.config import Settings, clear_settings_cache
from app.main import app
from app.schemas.tag_classify import TagClassification
from app.services.llm_service import LLMService

from tests.test_llm_service import FakeClient, FakeResponse, make_settings


class FakeTagService:
    def __init__(self):
        self.settings = Settings(qwen_model="qwen3.8-max")
        self.last_request = None

    def classify_tag(self, request):
        self.last_request = request
        return TagClassification(
            tag_type=1,
            category_id=3,
            confidence=0.88,
            reason="属于长期参与的兴趣爱好",
            suggested_existing_tag_id=None,
        ), 42


def _client_with_fake(fake):
    app.dependency_overrides[get_llm_service] = lambda: fake
    return TestClient(app)


def teardown_function():
    app.dependency_overrides.clear()
    clear_settings_cache()


def _payload():
    return {
        "tag_name": "飞盘",
        "tag_type": 1,
        "description": "周末和朋友一起玩",
        "categories": [
            {"id": 3, "name": "运动健身", "tag_type": 1},
            {"id": 9, "name": "其他兴趣", "tag_type": 1},
            {"id": 12, "name": "运动技能", "tag_type": 2},
        ],
    }


def test_tag_classify_endpoint_returns_structured_result():
    fake = FakeTagService()
    client = _client_with_fake(fake)
    response = client.post("/api/v1/ai/tag-classify", json=_payload())

    assert response.status_code == 200
    body = response.json()
    assert body["success"] is True
    assert body["content"]["tag_type"] == 1
    assert body["content"]["category_id"] == 3
    assert body["content"]["confidence"] == 0.88
    assert body["content"]["suggested_existing_tag_id"] is None
    assert body["duration_ms"] == 42
    assert fake.last_request.tag_name == "飞盘"


def test_tag_classify_rejects_missing_categories():
    client = _client_with_fake(FakeTagService())
    response = client.post("/api/v1/ai/tag-classify", json={
        "tag_name": "飞盘",
        "tag_type": 1,
        "categories": [],
    })
    assert response.status_code == 422
    assert response.json()["error"]["code"] == "validation_error"


def test_tag_classify_rejects_invalid_confidence_schema():
    client = _client_with_fake(FakeTagService())
    response = client.post("/api/v1/ai/tag-classify", json={
        "tag_name": "飞盘",
        "tag_type": 3,
        "categories": [{"id": 3, "name": "运动健身", "tag_type": 1}],
    })
    assert response.status_code == 422


def test_llm_classify_tag_uses_strict_schema_and_candidate_categories():
    result = {
        "tag_type": 2,
        "category_id": 12,
        "confidence": 0.75,
        "reason": "需要练习才能掌握的能力",
        "suggested_existing_tag_id": None,
    }
    fake = FakeClient(result=FakeResponse(output_text=json.dumps(result, ensure_ascii=False)))
    service = LLMService(make_settings(), client=fake)
    request = _payload()
    request["tag_type"] = 1

    from app.schemas.tag_classify import TagClassifyRequest
    classified, duration = service.classify_tag(TagClassifyRequest(**request))

    assert classified.tag_type == 2
    assert classified.category_id == 12
    assert duration >= 0
    kwargs = fake.responses.last_kwargs
    text_format = kwargs["text"]["format"]
    assert text_format["type"] == "json_schema"
    assert text_format["strict"] is True
    assert text_format["name"] == "tag_classification"
    assert text_format["schema"]["additionalProperties"] is False
    # 候选分类（含跨类型的技能分类）必须进入提示词，供模型选择
    assert "id=12 名称=运动技能" in kwargs["input"]
    assert "id=3 名称=运动健身" in kwargs["input"]
    assert "飞盘" in kwargs["input"]
