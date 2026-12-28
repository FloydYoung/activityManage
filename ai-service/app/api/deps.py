"""FastAPI 依赖：服务实例与服务间 Token 校验。"""

from __future__ import annotations

import hmac
from typing import Optional

from fastapi import Header

from app.core.config import get_settings
from app.core.errors import AIError
from app.services.llm_service import LLMService


def get_llm_service() -> LLMService:
    return LLMService(get_settings())


def require_service_token(
    x_ai_service_token: Optional[str] = Header(default=None, alias="X-AI-Service-Token"),
) -> None:
    """预留 Spring Boot -> AI 服务调用认证；未配置 Token 时本地开发不启用。"""
    expected = get_settings().ai_service_token
    if not expected:
        return
    if not x_ai_service_token or not hmac.compare_digest(str(x_ai_service_token), expected):
        raise AIError(
            "unauthorized",
            "服务间认证失败",
            401,
        )
