"""活动兴趣标签建议的结构化请求/响应模型。"""

from __future__ import annotations

from typing import List, Optional

from pydantic import BaseModel, ConfigDict, Field


class InterestCategoryOption(BaseModel):
    model_config = ConfigDict(extra="forbid")

    id: int = Field(..., ge=1)
    name: str = Field(..., min_length=1, max_length=100)


class InterestTagCandidate(BaseModel):
    model_config = ConfigDict(extra="forbid")

    id: int = Field(..., ge=1)
    name: str = Field(..., min_length=1, max_length=50)
    category_id: int = Field(..., ge=1)
    category_name: str = Field(..., min_length=1, max_length=100)


class ActivityInterestTagRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    activity_name: str = Field(..., min_length=1, max_length=200)
    keywords: Optional[str] = Field(default=None, max_length=500)
    goal: Optional[str] = Field(default=None, max_length=1000)
    description: Optional[str] = Field(default=None, max_length=2000)
    activity_type: Optional[str] = Field(default=None, max_length=100)
    categories: List[InterestCategoryOption] = Field(..., min_length=1, max_length=50)
    tags: List[InterestTagCandidate] = Field(..., min_length=1, max_length=500)


class InterestTagSuggestion(BaseModel):
    model_config = ConfigDict(extra="forbid")

    tag_id: int = Field(..., ge=1, description="必须来自候选标签列表")
    tag_name: str = Field(..., min_length=1, max_length=50)
    reason: str = Field(..., min_length=1, max_length=200)
    confidence: float = Field(..., ge=0, le=1)


class CustomInterestTagSuggestion(BaseModel):
    model_config = ConfigDict(extra="forbid")

    tag_name: str = Field(..., min_length=1, max_length=50)
    category_name: str = Field(..., min_length=1, max_length=100)
    reason: str = Field(..., min_length=1, max_length=200)
    confidence: float = Field(..., ge=0, le=1)


class ActivityInterestTagPlan(BaseModel):
    model_config = ConfigDict(extra="forbid")

    interest_tags: List[InterestTagSuggestion] = Field(..., max_length=8)
    custom_tag_suggestions: List[CustomInterestTagSuggestion] = Field(..., max_length=3)


class ActivityInterestTagResponse(BaseModel):
    success: bool = True
    model: str
    content: ActivityInterestTagPlan
    duration_ms: int
