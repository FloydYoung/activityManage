from fastapi.testclient import TestClient

from app.api.deps import get_llm_service
from app.core.config import Settings, clear_settings_cache
from app.main import app
from app.schemas.activity_plan import (
    ActivityBudgetItem,
    ActivityMaterial,
    ActivityPlanDetail,
    ActivityProcessStep,
    ActivityStaffing,
    ActivityTimeLocation,
)


class FakePlanService:
    def __init__(self):
        self.settings = Settings(qwen_model="qwen3.8-max")

    def generate_activity_plan(self, request):
        return ActivityPlanDetail(
            activity_name="网络安全宣传",
            background_and_purpose="提升安全意识",
            activity_description="校园宣传活动",
            target_audience=request.target_audience,
            time_and_location=ActivityTimeLocation(time=request.schedule, location=request.location),
            activity_process=[ActivityProcessStep(stage="开场", time="10:00", content="介绍")],
            staffing=[ActivityStaffing(role="主持", responsibility="控场")],
            materials=[ActivityMaterial(item="横幅", quantity="1", note="")],
            budget_suggestions=[ActivityBudgetItem(item="物料", quantity="1批", amount=100.0, note="")],
            promotion_plan="公众号与班级群",
            risk_and_emergency_plan="雨天改线上",
            evaluation_method="问卷",
        ), 55


def teardown_function():
    app.dependency_overrides.clear()
    clear_settings_cache()


def test_activity_plan_generation_endpoint():
    app.dependency_overrides[get_llm_service] = lambda: FakePlanService()
    client = TestClient(app)
    response = client.post(
        "/api/v1/ai/activity-plan",
        json={
            "topic": "网络安全",
            "activity_type": "学术讲座",
            "goal": "提高意识",
            "target_audience": "学生",
            "expected_participants": 100,
            "schedule": "11月28日",
            "location": "报告厅",
            "budget": "1000",
            "additional_requirements": "需要互动",
        },
    )
    assert response.status_code == 200
    body = response.json()
    assert body["success"] is True
    assert body["content"]["activity_name"] == "网络安全宣传"
    assert body["content"]["target_audience"] == "学生"
    assert body["content"]["time_and_location"]["location"] == "报告厅"
    assert body["duration_ms"] == 55


def test_activity_plan_missing_required_field():
    app.dependency_overrides[get_llm_service] = lambda: FakePlanService()
    client = TestClient(app)
    response = client.post("/api/v1/ai/activity-plan", json={"topic": "网络安全"})
    assert response.status_code == 422
    assert response.json()["error"]["code"] == "validation_error"
