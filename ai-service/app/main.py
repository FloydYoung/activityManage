"""ActivityManage AI Service 入口。"""

from __future__ import annotations

import logging

import uvicorn
from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.api.routes import (
    activity_feedback,
    activity_interest_tags,
    activity_plan,
    generation,
    health,
    tag_classify,
)
from app.core.config import get_settings
from app.core.errors import AIError

logger = logging.getLogger(__name__)
settings = get_settings()

app = FastAPI(
    title=settings.app_name,
    version="0.1.0",
    description="高校学生活动管理系统 AI 服务",
)
app.include_router(health.router)
app.include_router(generation.router)
app.include_router(activity_plan.router)
app.include_router(tag_classify.router)
app.include_router(activity_interest_tags.router)
app.include_router(activity_feedback.router)


@app.exception_handler(AIError)
async def handle_ai_error(request: Request, exc: AIError) -> JSONResponse:
    content = {
        "success": False,
        "model": settings.qwen_model,
        "error": {
            "code": exc.code,
            "message": exc.message,
        },
    }
    if exc.duration_ms is not None:
        content["duration_ms"] = exc.duration_ms
    return JSONResponse(status_code=exc.status_code, content=content)


@app.exception_handler(RequestValidationError)
async def handle_validation_error(request: Request, exc: RequestValidationError) -> JSONResponse:
    return JSONResponse(
        status_code=422,
        content={
            "success": False,
            "model": settings.qwen_model,
            "error": {
                "code": "validation_error",
                "message": "请求参数不合法",
            },
        },
    )


@app.exception_handler(Exception)
async def handle_unexpected_error(request: Request, exc: Exception) -> JSONResponse:
    # 不向前端返回堆栈、供应商原始响应或认证信息。
    logger.exception("unexpected_ai_service_error type=%s", type(exc).__name__)
    return JSONResponse(
        status_code=500,
        content={
            "success": False,
            "model": settings.qwen_model,
            "error": {
                "code": "internal_error",
                "message": "AI 服务内部错误",
            },
        },
    )


if __name__ == "__main__":
    uvicorn.run(
        "app.main:app",
        host=settings.app_host,
        port=settings.app_port,
        reload=False,
    )
