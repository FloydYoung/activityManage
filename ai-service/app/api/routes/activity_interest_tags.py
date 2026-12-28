"""活动兴趣标签建议接口（只生成建议，不写标签字典、不创建活动）。"""

from __future__ import annotations

from fastapi import APIRouter, Depends

from app.api.deps import get_llm_service, require_service_token
from app.schemas.activity_interest_tags import (
    ActivityInterestTagRequest,
    ActivityInterestTagResponse,
)
from app.services.llm_service import LLMService

router = APIRouter(tags=["activity-interest-tags"])


@router.post(
    "/api/v1/ai/activity-interest-tags",
    response_model=ActivityInterestTagResponse,
)
def activity_interest_tags(
    request: ActivityInterestTagRequest,
    service: LLMService = Depends(get_llm_service),
    _: None = Depends(require_service_token),
) -> ActivityInterestTagResponse:
    result, duration = service.generate_activity_interest_tags(request)
    return ActivityInterestTagResponse(
        success=True,
        model=service.settings.qwen_model,
        content=result,
        duration_ms=duration,
    )
