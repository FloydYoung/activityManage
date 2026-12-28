import json

from fastapi.testclient import TestClient

from app.api.deps import get_llm_service
from app.core.config import Settings, clear_settings_cache
from app.main import app
from app.schemas.activity_feedback import ActivityFeedbackAnalysis
from app.services.llm_service import LLMService

from tests.test_llm_service import FakeClient, FakeResponse, make_settings


class FakeFeedbackService:
    def __init__(self):
        self.settings = Settings(qwen_model="qwen3.8-max")
        self.last_request = None

    def analyze_activity_feedback(self, request):
        self.last_request = request
        return ActivityFeedbackAnalysis(
            overall_summary="整体反馈较好",
            satisfaction_analysis="满意度较高",
            strengths=["讲解清晰"],
            problems=["时间安排偏紧"],
            organization_feedback="组织较顺畅",
            content_feedback="内容实用",
            improvement_suggestions=["优化时间安排"],
            positive_feedback=["认可讲解"],
            negative_feedback=["时间紧张"],
            limitations="样本量有限",
        ), 60


def _client_with_fake(fake):
    app.dependency_overrides[get_llm_service] = lambda: fake
    return TestClient(app)


def teardown_function():
    app.dependency_overrides.clear()
    clear_settings_cache()


def _payload(texts=None):
    return {
        "activity_name": "网络安全宣传",
        "activity_type": "学术讲座",
        "total_evaluations": 3,
        "average_rating": 4.0,
        "text_evaluation_count": 2 if texts else 0,
        "rating_distribution": [
            {"rating": 1, "count": 0, "percentage": 0.0},
            {"rating": 2, "count": 0, "percentage": 0.0},
            {"rating": 3, "count": 1, "percentage": 33.3},
            {"rating": 4, "count": 1, "percentage": 33.3},
            {"rating": 5, "count": 1, "percentage": 33.3},
        ],
        "feedback_texts": texts if texts is not None else ["讲解清晰", "时间有点紧"],
    }


def test_activity_feedback_endpoint_returns_structured_result():
    fake = FakeFeedbackService()
    client = _client_with_fake(fake)
    response = client.post("/api/v1/ai/activity-feedback-analysis", json=_payload())

    assert response.status_code == 200
    body = response.json()
    assert body["success"] is True
    assert body["content"]["overall_summary"] == "整体反馈较好"
    assert body["content"]["strengths"] == ["讲解清晰"]
    assert body["content"]["limitations"] == "样本量有限"
    assert body["duration_ms"] == 60
    assert fake.last_request.activity_name == "网络安全宣传"


def test_activity_feedback_rejects_missing_distribution():
    client = _client_with_fake(FakeFeedbackService())
    payload = _payload()
    payload["rating_distribution"] = []
    response = client.post("/api/v1/ai/activity-feedback-analysis", json=payload)
    assert response.status_code == 422
    assert response.json()["error"]["code"] == "validation_error"


def test_llm_feedback_uses_strict_schema_and_anonymous_texts():
    result = {
        "overall_summary": "整体反馈较好",
        "satisfaction_analysis": "满意度较高",
        "strengths": ["讲解清晰"],
        "problems": [],
        "organization_feedback": "组织顺畅",
        "content_feedback": "内容实用",
        "improvement_suggestions": [],
        "positive_feedback": ["认可讲解"],
        "negative_feedback": [],
        "limitations": "样本量有限",
    }
    fake = FakeClient(result=FakeResponse(output_text=json.dumps(result, ensure_ascii=False)))
    service = LLMService(make_settings(), client=fake)
    from app.schemas.activity_feedback import ActivityFeedbackAnalysisRequest
    request = ActivityFeedbackAnalysisRequest(**_payload())

    analysis, duration = service.analyze_activity_feedback(request)

    assert analysis.overall_summary == "整体反馈较好"
    assert duration >= 0
    kwargs = fake.responses.last_kwargs
    text_format = kwargs["text"]["format"]
    assert text_format["type"] == "json_schema"
    assert text_format["strict"] is True
    assert text_format["name"] == "activity_feedback_analysis"
    assert text_format["schema"]["additionalProperties"] is False
    assert "网络安全宣传" in kwargs["input"]
    assert "讲解清晰" in kwargs["input"]
    assert "不得虚构" in kwargs["input"]


def test_llm_feedback_no_text_prompt_marks_limitation():
    result = {
        "overall_summary": "仅有评分数据",
        "satisfaction_analysis": "平均分较高",
        "strengths": [],
        "problems": [],
        "organization_feedback": "缺少文字评价，无法判断",
        "content_feedback": "缺少文字评价，无法判断",
        "improvement_suggestions": [],
        "positive_feedback": [],
        "negative_feedback": [],
        "limitations": "本次仅有评分数据",
    }
    fake = FakeClient(result=FakeResponse(output_text=json.dumps(result, ensure_ascii=False)))
    service = LLMService(make_settings(), client=fake)
    from app.schemas.activity_feedback import ActivityFeedbackAnalysisRequest
    request = ActivityFeedbackAnalysisRequest(**_payload(texts=[]))
    service.analyze_activity_feedback(request)

    prompt = fake.responses.last_kwargs["input"]
    assert "（无文字评价）" in prompt
    assert "text_evaluation_count 为 0" in prompt
