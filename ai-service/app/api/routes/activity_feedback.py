"""AI 活动反馈分析接口（只分析匿名评价，不写数据库）。"""

from __future__ import annotations

from fastapi import APIRouter, Depends

from app.api.deps import get_llm_service, require_service_token
from app.schemas.activity_feedback import (
    ActivityFeedbackAnalysisRequest,
    ActivityFeedbackAnalysisResponse,
)
from app.services.llm_service import LLMService

router = APIRouter(tags=["activity-feedback"])


@router.post(
    "/api/v1/ai/activity-feedback-analysis",
    response_model=ActivityFeedbackAnalysisResponse,
)
def activity_feedback_analysis(
    request: ActivityFeedbackAnalysisRequest,
    service: LLMService = Depends(get_llm_service),
    _: None = Depends(require_service_token),
) -> ActivityFeedbackAnalysisResponse:
    result, duration = service.analyze_activity_feedback(request)
    return ActivityFeedbackAnalysisResponse(
        success=True,
        model=service.settings.qwen_model,
        content=result,
        duration_ms=duration,
    )
