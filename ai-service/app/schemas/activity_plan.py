"""AI 活动策划助手的结构化请求/响应模型。"""

from __future__ import annotations

import re
from typing import List, Optional

from pydantic import BaseModel, ConfigDict, Field, field_validator


class ActivityPlanningRequest(BaseModel):
    topic: str = Field(..., min_length=1, max_length=500)
    activity_type: str = Field(..., min_length=1, max_length=100)
    goal: str = Field(..., min_length=1, max_length=1000)
    target_audience: str = Field(..., min_length=1, max_length=500)
    expected_participants: int = Field(..., ge=1, le=100000)
    schedule: str = Field(..., min_length=1, max_length=500)
    location: str = Field(..., min_length=1, max_length=500)
    budget: Optional[str] = Field(default=None, max_length=500)
    additional_requirements: Optional[str] = Field(default=None, max_length=2000)


_PLACEHOLDER_VALUES = {"quantity", "string", "null", "none", "item", "note", "amount", "role", "stage", "content", ":"}


def _clean_quantity(value):
    """数量必须是实际数量文本；拒绝模型把字段名/占位符当作数量。"""
    if value is None:
        return None
    if not isinstance(value, str):
        raise ValueError("quantity must be a string or null")
    cleaned = value.strip()
    if not cleaned:
        raise ValueError("quantity cannot be empty")
    if cleaned.lower() in _PLACEHOLDER_VALUES:
        raise ValueError("quantity placeholder is not allowed")
    if re.search(r"#\{.*\}|\{\{.*\}\}", cleaned):
        raise ValueError("quantity template placeholder is not allowed")
    return cleaned


class ActivityTimeLocation(BaseModel):
    model_config = ConfigDict(extra="forbid")

    time: str
    location: str


class ActivityProcessStep(BaseModel):
    model_config = ConfigDict(extra="forbid")

    stage: str
    time: str
    content: str


class ActivityStaffing(BaseModel):
    model_config = ConfigDict(extra="forbid")

    role: str
    responsibility: str


class ActivityMaterial(BaseModel):
    model_config = ConfigDict(extra="forbid")

    item: str = Field(..., min_length=1, max_length=200, description="物资名称")
    quantity: str = Field(..., min_length=1, max_length=100,
                          description="实际数量，例如 1 批、2 个、10 份；不得填写字段名")
    note: str = Field(default="", max_length=500, description="物资备注")

    @field_validator("quantity", mode="before")
    @classmethod
    def quantity_must_be_actual(cls, value):
        return _clean_quantity(value)


class ActivityBudgetItem(BaseModel):
    model_config = ConfigDict(extra="forbid")

    item: str = Field(..., min_length=1, max_length=200, description="预算项目名称，例如场地、物料、宣传")
    quantity: Optional[str] = Field(
        default=None,
        max_length=100,
        description="实际数量，例如 1 批、2 个、10 份；不确定用 null；不得填写字段名",
    )
    amount: Optional[float] = Field(
        default=None,
        ge=0,
        description="人民币元金额，必须是 JSON number；0 表示零预算，无法确定用 null",
    )
    note: str = Field(default="", max_length=500, description="预算备注")

    @field_validator("quantity", mode="before")
    @classmethod
    def quantity_must_be_actual(cls, value):
        return _clean_quantity(value)

    @field_validator("amount", mode="before")
    @classmethod
    def amount_must_be_numeric(cls, value):
        """金额只接受数值或 null，拒绝非法字符串/JSON 片段。"""
        if value is None:
            return None
        if isinstance(value, bool) or not isinstance(value, (int, float)):
            raise ValueError("budget amount must be a JSON number or null")
        if value < 0:
            raise ValueError("budget amount must be non-negative")
        return float(value)


class ActivityPlanDetail(BaseModel):
    model_config = ConfigDict(extra="forbid")

    activity_name: str
    background_and_purpose: str
    activity_description: str
    target_audience: str
    time_and_location: ActivityTimeLocation
    activity_process: List[ActivityProcessStep]
    staffing: List[ActivityStaffing]
    materials: List[ActivityMaterial]
    budget_suggestions: List[ActivityBudgetItem]
    promotion_plan: str
    risk_and_emergency_plan: str
    evaluation_method: str


class ActivityPlanningResponse(BaseModel):
    success: bool = True
    model: str
    content: ActivityPlanDetail
    duration_ms: int
