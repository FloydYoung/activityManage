"""AI 活动策划助手接口（仅基础设施，不自动创建/审核/发布活动）。"""

from __future__ import annotations

from fastapi import APIRouter, Depends

from app.api.deps import get_llm_service, require_service_token
from app.schemas.activity_plan import ActivityPlanningRequest, ActivityPlanningResponse
from app.services.llm_service import LLMService

router = APIRouter(tags=["activity-plan"])


@router.post("/api/v1/ai/activity-plan", response_model=ActivityPlanningResponse)
def activity_plan(
    request: ActivityPlanningRequest,
    service: LLMService = Depends(get_llm_service),
    _: None = Depends(require_service_token),
) -> ActivityPlanningResponse:
    plan, duration = service.generate_activity_plan(request)
    return ActivityPlanningResponse(
        success=True,
        model=service.settings.qwen_model,
        content=plan,
        duration_ms=duration,
    )
