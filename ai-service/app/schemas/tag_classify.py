"""学生自定义标签 AI 分类的结构化请求/响应模型。"""

from __future__ import annotations

from typing import List, Optional

from pydantic import BaseModel, ConfigDict, Field


class TagCategoryOption(BaseModel):
    model_config = ConfigDict(extra="forbid")

    id: int = Field(..., ge=1)
    name: str = Field(..., min_length=1, max_length=100)
    tag_type: int = Field(..., ge=1, le=2)


class TagClassifyRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    tag_name: str = Field(..., min_length=1, max_length=50)
    tag_type: int = Field(..., ge=1, le=2, description="1=兴趣，2=技能")
    description: Optional[str] = Field(default=None, max_length=255)
    categories: List[TagCategoryOption] = Field(..., min_length=1, max_length=100)


class TagClassification(BaseModel):
    model_config = ConfigDict(extra="forbid")

    tag_type: int = Field(..., ge=1, le=2, description="1=兴趣，2=技能")
    category_id: int = Field(..., ge=1, description="必须来自候选分类列表")
    confidence: float = Field(..., ge=0, le=1)
    reason: str = Field(..., min_length=1, max_length=200)
    suggested_existing_tag_id: Optional[int] = Field(
        default=None,
        description="没有可复用的已有标签时返回 null",
    )


class TagClassifyResponse(BaseModel):
    success: bool = True
    model: str
    content: TagClassification
    duration_ms: int
