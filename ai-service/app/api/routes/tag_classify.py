"""学生自定义标签语义分类接口（只做分类建议，不直接写数据库）。"""

from __future__ import annotations

from fastapi import APIRouter, Depends

from app.api.deps import get_llm_service, require_service_token
from app.schemas.tag_classify import TagClassifyRequest, TagClassifyResponse
from app.services.llm_service import LLMService

router = APIRouter(tags=["tag-classify"])


@router.post("/api/v1/ai/tag-classify", response_model=TagClassifyResponse)
def tag_classify(
    request: TagClassifyRequest,
    service: LLMService = Depends(get_llm_service),
    _: None = Depends(require_service_token),
) -> TagClassifyResponse:
    result, duration = service.classify_tag(request)
    return TagClassifyResponse(
        success=True,
        model=service.settings.qwen_model,
        content=result,
        duration_ms=duration,
    )
