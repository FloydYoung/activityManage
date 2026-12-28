"""AI 活动反馈分析的结构化请求/响应模型。"""

from __future__ import annotations

from typing import List, Optional

from pydantic import BaseModel, ConfigDict, Field


class FeedbackRatingDistribution(BaseModel):
    model_config = ConfigDict(extra="forbid")

    rating: int = Field(..., ge=1, le=5)
    count: int = Field(..., ge=0)
    percentage: float = Field(..., ge=0, le=100)


class ActivityFeedbackAnalysisRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    activity_name: str = Field(..., min_length=1, max_length=200)
    activity_type: Optional[str] = Field(default=None, max_length=100)
    total_evaluations: int = Field(..., ge=1)
    average_rating: Optional[float] = Field(default=None, ge=1, le=5)
    text_evaluation_count: int = Field(..., ge=0)
    rating_distribution: List[FeedbackRatingDistribution] = Field(..., min_length=5, max_length=5)
    feedback_texts: List[str] = Field(...)


class ActivityFeedbackAnalysis(BaseModel):
    model_config = ConfigDict(extra="forbid")

    overall_summary: str = Field(..., min_length=1, max_length=2000)
    satisfaction_analysis: str = Field(..., min_length=1, max_length=2000)
    strengths: List[str] = Field(...)
    problems: List[str] = Field(...)
    organization_feedback: str = Field(..., min_length=1, max_length=2000)
    content_feedback: str = Field(..., min_length=1, max_length=2000)
    improvement_suggestions: List[str] = Field(...)
    positive_feedback: List[str] = Field(...)
    negative_feedback: List[str] = Field(...)
    limitations: str = Field(..., min_length=1, max_length=2000)


class ActivityFeedbackAnalysisResponse(BaseModel):
    success: bool = True
    model: str
    content: ActivityFeedbackAnalysis
    duration_ms: int
