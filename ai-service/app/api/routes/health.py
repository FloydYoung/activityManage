"""健康检查：不调用模型，不消耗 API 额度。"""

from __future__ import annotations

from fastapi import APIRouter

from app.core.config import get_settings

router = APIRouter(tags=["health"])


@router.get("/api/v1/ai/health")
def health() -> dict:
    settings = get_settings()
    return {
        "service": settings.app_name,
        "status": "UP",
        "model": settings.qwen_model,
        "api_key_configured": settings.api_key_configured,
        "base_url_configured": settings.base_url_configured,
        "environment": settings.app_env,
    }
