"""模型连通性与结构化输出测试接口。

本阶段只验证基础设施，不包含活动策划助手业务。
"""

from __future__ import annotations

from fastapi import APIRouter, Depends

from app.api.deps import get_llm_service, require_service_token
from app.schemas.generation import (
    StructuredGenerationRequest,
    StructuredGenerationResponse,
    TextGenerationRequest,
    TextGenerationResponse,
)
from app.services.llm_service import LLMService

router = APIRouter(tags=["ai-test"])


@router.post("/api/v1/ai/test-generation", response_model=TextGenerationResponse)
def test_generation(
    request: TextGenerationRequest,
    service: LLMService = Depends(get_llm_service),
    _: None = Depends(require_service_token),
) -> TextGenerationResponse:
    content, duration = service.generate_text(request.prompt)
    return TextGenerationResponse(
        success=True,
        model=service.settings.qwen_model,
        content=content,
        duration_ms=duration,
    )


@router.post(
    "/api/v1/ai/test-structured-generation",
    response_model=StructuredGenerationResponse,
)
def test_structured_generation(
    request: StructuredGenerationRequest,
    service: LLMService = Depends(get_llm_service),
    _: None = Depends(require_service_token),
) -> StructuredGenerationResponse:
    plan, duration = service.generate_structured(request.topic)
    return StructuredGenerationResponse(
        success=True,
        model=service.settings.qwen_model,
        content=plan,
        duration_ms=duration,
    )
