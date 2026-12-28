import json

from fastapi.testclient import TestClient

from app.api.deps import get_llm_service
from app.core.config import Settings, clear_settings_cache
from app.main import app
from app.schemas.activity_interest_tags import (
    ActivityInterestTagPlan,
    CustomInterestTagSuggestion,
    InterestTagSuggestion,
)
from app.services.llm_service import LLMService

from tests.test_llm_service import FakeClient, FakeResponse, make_settings


class FakeInterestTagService:
    def __init__(self):
        self.settings = Settings(qwen_model="qwen3.8-max")
        self.last_request = None

    def generate_activity_interest_tags(self, request):
        self.last_request = request
        return ActivityInterestTagPlan(
            interest_tags=[
                InterestTagSuggestion(
                    tag_id=1,
                    tag_name="编程",
                    reason="活动包含编程实践",
                    confidence=0.95,
                )
            ],
            custom_tag_suggestions=[
                CustomInterestTagSuggestion(
                    tag_name="算法竞赛",
                    category_name="科技创新",
                    reason="活动包含算法挑战",
                    confidence=0.8,
                )
            ],
        ), 50


def _client_with_fake(fake):
    app.dependency_overrides[get_llm_service] = lambda: fake
    return TestClient(app)


def teardown_function():
    app.dependency_overrides.clear()
    clear_settings_cache()


def _payload():
    return {
        "activity_name": "校园编程马拉松",
        "keywords": "编程、人工智能、团队协作、创新实践",
        "goal": "提升学生编程实践能力",
        "description": "组队完成编程挑战",
        "activity_type": "科技竞赛",
        "categories": [
            {"id": 1, "name": "科技创新"},
            {"id": 9, "name": "其他兴趣"},
        ],
        "tags": [
            {"id": 1, "name": "编程", "category_id": 1, "category_name": "科技创新"},
            {"id": 2, "name": "人工智能", "category_id": 1, "category_name": "科技创新"},
        ],
    }


def test_activity_interest_tags_endpoint_returns_structured_result():
    fake = FakeInterestTagService()
    client = _client_with_fake(fake)
    response = client.post("/api/v1/ai/activity-interest-tags", json=_payload())

    assert response.status_code == 200
    body = response.json()
    assert body["success"] is True
    assert body["content"]["interest_tags"][0]["tag_id"] == 1
    assert body["content"]["interest_tags"][0]["confidence"] == 0.95
    assert body["content"]["custom_tag_suggestions"][0]["tag_name"] == "算法竞赛"
    assert body["duration_ms"] == 50
    assert fake.last_request.activity_name == "校园编程马拉松"


def test_activity_interest_tags_rejects_empty_candidates():
    client = _client_with_fake(FakeInterestTagService())
    payload = _payload()
    payload["tags"] = []
    response = client.post("/api/v1/ai/activity-interest-tags", json=payload)
    assert response.status_code == 422
    assert response.json()["error"]["code"] == "validation_error"


def test_llm_interest_tags_uses_strict_schema_and_candidate_list():
    result = {
        "interest_tags": [
            {"tag_id": 2, "tag_name": "人工智能", "reason": "活动涉及人工智能", "confidence": 0.9}
        ],
        "custom_tag_suggestions": [],
    }
    fake = FakeClient(result=FakeResponse(output_text=json.dumps(result, ensure_ascii=False)))
    service = LLMService(make_settings(), client=fake)
    from app.schemas.activity_interest_tags import ActivityInterestTagRequest
    request = ActivityInterestTagRequest(**_payload())

    plan, duration = service.generate_activity_interest_tags(request)

    assert plan.interest_tags[0].tag_id == 2
    assert duration >= 0
    kwargs = fake.responses.last_kwargs
    text_format = kwargs["text"]["format"]
    assert text_format["type"] == "json_schema"
    assert text_format["strict"] is True
    assert text_format["name"] == "activity_interest_tags"
    assert text_format["schema"]["additionalProperties"] is False
    assert "id=1 名称=编程" in kwargs["input"]
    assert "id=2 名称=人工智能" in kwargs["input"]
    assert "校园编程马拉松" in kwargs["input"]
