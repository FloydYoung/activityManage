"""AI 测试接口的请求 / 响应 Pydantic 模型。"""

from __future__ import annotations

from typing import List

from pydantic import BaseModel, ConfigDict, Field


class TextGenerationRequest(BaseModel):
    prompt: str = Field(..., min_length=1, max_length=8000, description="普通文本生成提示词")


class StructuredGenerationRequest(BaseModel):
    topic: str = Field(..., min_length=1, max_length=500, description="结构化活动方案主题")


class ActivityPlan(BaseModel):
    """结构化输出测试结构；本阶段不代表已开发活动策划业务。"""

    model_config = ConfigDict(extra="forbid")

    activity_name: str = Field(..., description="活动名称")
    activity_goal: str = Field(..., description="活动目标")
    activity_description: str = Field(..., description="活动简介")
    activity_process: List[str] = Field(..., description="活动环节列表")


class TextGenerationResponse(BaseModel):
    success: bool = True
    model: str
    content: str
    duration_ms: int


class StructuredGenerationResponse(BaseModel):
    success: bool = True
    model: str
    content: ActivityPlan
    duration_ms: int
