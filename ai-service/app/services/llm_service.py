"""阿里云百炼（通义千问）Responses API 客户端封装。

注意：
- 使用 OpenAI Python SDK 仅作为兼容协议客户端，实际 base_url 必须是用户配置的百炼
  华北2（北京）Endpoint，禁止连接 OpenAI 官方服务。
- 本模块不读取/打印 API Key 或认证请求头；错误只返回受控文案。
"""

from __future__ import annotations

import json
import logging
import time
from typing import Any, Callable, Dict, Optional, Tuple
from urllib.parse import urlparse

import httpx
from openai import (
    APIConnectionError,
    APIStatusError,
    APITimeoutError,
    AuthenticationError,
    BadRequestError,
    NotFoundError,
    OpenAI,
    PermissionDeniedError,
    RateLimitError,
)
from pydantic import ValidationError

from app.core.config import Settings
from app.core.errors import AIError
from app.schemas.activity_feedback import (
    ActivityFeedbackAnalysis,
    ActivityFeedbackAnalysisRequest,
)
from app.schemas.activity_interest_tags import (
    ActivityInterestTagPlan,
    ActivityInterestTagRequest,
)
from app.schemas.activity_plan import ActivityPlanDetail, ActivityPlanningRequest
from app.schemas.generation import ActivityPlan
from app.schemas.tag_classify import TagClassification, TagClassifyRequest

logger = logging.getLogger(__name__)


class LLMService:
    def __init__(self, settings: Settings, client: Optional[Any] = None) -> None:
        self.settings = settings
        self._client = client

    # ---------- public API ----------

    def generate_text(self, prompt: str) -> Tuple[str, int]:
        started = time.perf_counter()
        response = self._call_with_retry(
            self._client_instance().responses.create,
            model=self.settings.qwen_model,
            input=prompt,
            timeout=self.settings.ai_request_timeout,
        )
        content = self._extract_text(response, started)
        duration = self._duration(started)
        logger.info(
            "llm_request_completed mode=text model=%s duration_ms=%s",
            self.settings.qwen_model,
            duration,
        )
        return content, duration

    def generate_structured(self, topic: str) -> Tuple[ActivityPlan, int]:
        prompt = (
            "请围绕以下主题生成一份活动方案，并严格按给定 JSON Schema 返回，"
            "不要输出 Markdown 代码块或额外说明。主题：" + topic
        )
        return self._generate_structured_model(prompt, ActivityPlan, "activity_plan", "structured")

    def generate_activity_plan(self, request: ActivityPlanningRequest) -> Tuple[ActivityPlanDetail, int]:
        lines = [
            "请根据以下活动需求，生成一份完整、可执行、适合高校校园的中文活动策划方案。",
            "必须严格按给定 JSON Schema 返回，不要输出 Markdown 代码块或额外说明。",
            "活动主题：" + request.topic,
            "活动类型：" + request.activity_type,
            "活动目标：" + request.goal,
            "目标参与群体：" + request.target_audience,
            "预计参与人数：" + str(request.expected_participants),
            "活动时长或举办日期：" + request.schedule,
            "活动地点或场地要求：" + request.location,
            "活动预算：" + (request.budget or "未提供，请给出合理预算建议"),
            "其他补充要求：" + (request.additional_requirements or "无"),
            "输出要求：budget_suggestions 每项必须区分 item（项目名称）、quantity（实际数量，"
            "例如 1 批、2 个、10 份）、amount（人民币元金额，必须是 JSON number，例如 0、100、200.5；"
            "无法确定用 null）、note（备注）。materials 的 quantity 也必须填写实际数量。"
            "所有 quantity 不得填写字段名 quantity、string、:、#{...} 或 {{...}} 等占位形式；"
            "不得把 JSON 片段、括号或非金额文本放入 amount；零预算明确写 0。",
            "在保证内容可执行的前提下控制冗余：activity_process 6-8 项，staffing 5-6 项，"
            "materials 8-12 项，budget_suggestions 6-10 项；不要把同一内容在多个部分重复。",
        ]
        prompt = chr(10).join(lines)
        return self._generate_structured_model(
            prompt, ActivityPlanDetail, "activity_plan_detail", "activity_plan",
            reasoning={"effort": "low"},
        )

    def classify_tag(self, request: TagClassifyRequest) -> Tuple[TagClassification, int]:
        interest = [c for c in request.categories if c.tag_type == 1]
        skill = [c for c in request.categories if c.tag_type == 2]

        def format_categories(items: list) -> str:
            return "；".join(f"id={c.id} 名称={c.name}" for c in items) or "无"

        type_name = "兴趣" if request.tag_type == 1 else "技能"
        lines = [
            "你是高校学生兴趣与技能标签分类助手。请判断下面这个自定义标签属于兴趣还是技能，"
            "并从给定的候选一级分类中选择最合适的一个。",
            "必须严格按给定 JSON Schema 返回，不要输出 Markdown、代码块或额外说明。",
            "标签名称：" + request.tag_name,
            "学生当前选择：学生将标签填写在「" + type_name + "」入口。",
            "标签说明：" + (request.description or "无"),
            "兴趣候选分类：" + format_categories(interest),
            "技能候选分类：" + format_categories(skill),
            "判定规则：",
            "1. tag_type 只能是 1（兴趣）或 2（技能）；兴趣是长期喜好/参与倾向，技能是可通过训练掌握并用于任务的能力。",
            "2. category_id 必须从上述候选列表中选择，且分类的 tag_type 必须与返回的 tag_type 一致。",
            "3. confidence 为 0 到 1 之间的小数，表示判断把握；不确定时降低该值。",
            "4. reason 用不超过 100 个中文字符说明判断依据，不要复述标签名。",
            "5. 无法确定可复用标签时 suggested_existing_tag_id 返回 null；不要编造 ID。",
        ]
        prompt = chr(10).join(lines)
        return self._generate_structured_model(
            prompt, TagClassification, "tag_classification", "tag_classify",
            reasoning={"effort": "low"},
        )

    def generate_activity_interest_tags(
        self, request: ActivityInterestTagRequest
    ) -> Tuple[ActivityInterestTagPlan, int]:
        category_text = "；".join(
            f"id={c.id} 名称={c.name}" for c in request.categories
        )
        tag_text = "；".join(
            f"id={t.id} 名称={t.name} 分类={t.category_name}"
            for t in request.tags
        )
        lines = [
            "你是高校活动兴趣标签推荐助手。请根据活动信息，从候选兴趣标签中选出 3 到 8 个最相关的标签。",
            "必须严格按给定 JSON Schema 返回，不要输出 Markdown、代码块或额外说明。",
            "活动名称：" + request.activity_name,
            "活动关键词：" + (request.keywords or "无"),
            "活动类型：" + (request.activity_type or "未提供"),
            "活动目标：" + (request.goal or "未提供"),
            "活动描述：" + (request.description or "未提供"),
            "候选兴趣分类：" + category_text,
            "候选兴趣标签：" + tag_text,
            "推荐规则：",
            "1. interest_tags 只能从候选标签中选择，tag_id 必须与候选列表一致，不得虚构标签或分类。",
            "2. 只推荐兴趣标签，不得混入技能标签；推荐内容必须与活动关键词、目标或描述明确相关。",
            "3. 优先复用已有标签，推荐 3-8 个；置信度低或关联弱的标签不要放入结果。",
            "4. reason 用不超过 80 个中文字符说明该标签与活动的关联，不要复述标签名。",
            "5. 如果候选标签确实无法表达活动特点，可在 custom_tag_suggestions 中提出最多 3 个自定义建议；",
            "   自定义建议的 category_name 必须来自候选兴趣分类，且不得与候选标签重复。",
            "6. 自定义建议只作为建议，不会被自动写入标签库。confidence 为 0 到 1 的小数。",
        ]
        prompt = chr(10).join(lines)
        return self._generate_structured_model(
            prompt, ActivityInterestTagPlan, "activity_interest_tags", "interest_tags",
            reasoning={"effort": "low"},
        )

    def analyze_activity_feedback(
        self, request: ActivityFeedbackAnalysisRequest
    ) -> Tuple[ActivityFeedbackAnalysis, int]:
        distribution = "；".join(
            f"{item.rating}星 {item.count}条（{item.percentage}%）"
            for item in request.rating_distribution
        )
        average = "无" if request.average_rating is None else str(request.average_rating)
        if request.feedback_texts:
            texts = chr(10).join(
                f"{index + 1}. {text}" for index, text in enumerate(request.feedback_texts)
            )
        else:
            texts = "（无文字评价）"

        lines = [
            "你是高校活动反馈分析助手。请只根据下面提供的匿名评分统计和匿名文字评价，生成结构化的活动反馈分析。",
            "必须严格按给定 JSON Schema 返回，不要输出 Markdown、代码块或额外说明。",
            "活动名称：" + request.activity_name,
            "活动类型：" + (request.activity_type or "未提供"),
            "有效评价人数：" + str(request.total_evaluations),
            "平均评分（1-5）：" + average,
            "有文字评价数量：" + str(request.text_evaluation_count),
            "评分分布：" + distribution,
            "匿名文字评价（不含学生身份）：",
            texts,
            "分析规则：",
            "1. 所有结论必须以提供的评分统计和文字评价为依据，不得虚构学生评价、评分或反馈事实。",
            "2. 没有明确证据时，应写明无法判断，不要强行推断。",
            "3. 区分普遍意见与个别意见；存在明显分歧时，正面和负面反馈都要呈现。不得把少数意见描述为全体学生普遍意见。",
            "4. improvement_suggestions 是你基于反馈提出的改进建议，不得表述为学生真实提出的意见。",
            "5. 如果 text_evaluation_count 为 0：strengths、problems、positive_feedback、negative_feedback 必须返回空数组；",
            "   organization_feedback 和 content_feedback 明确说明缺少文字评价、无法判断；limitations 必须说明仅有评分数据。",
            "6. 如果存在文字评价，strengths/problems 只归纳文字中明确出现的内容；positive_feedback/negative_feedback 使用概括性表述，不冒用学生口吻。",
            "7. limitations 说明数据范围、样本量与无法判断的部分；所有字段使用中文。",
        ]
        prompt = chr(10).join(lines)
        return self._generate_structured_model(
            prompt, ActivityFeedbackAnalysis, "activity_feedback_analysis", "activity_feedback",
            reasoning={"effort": "low"},
        )

    def _generate_structured_model(self, prompt: str, model_type: Any, schema_name: str,
                                   log_mode: str, reasoning: Optional[dict] = None) -> Tuple[Any, int]:
        started = time.perf_counter()
        schema = self._strict_schema(model_type.model_json_schema())
        request_kwargs = {
            "model": self.settings.qwen_model,
            "input": prompt,
            "text": {
                "format": {
                    "type": "json_schema",
                    "name": schema_name,
                    "schema": schema,
                    "strict": True,
                }
            },
            "timeout": self.settings.ai_request_timeout,
        }
        if reasoning is not None:
            request_kwargs["reasoning"] = reasoning
        response = self._call_with_retry(
            self._client_instance().responses.create,
            **request_kwargs,
        )
        raw = self._extract_text(response, started)
        try:
            data = json.loads(raw)
        except (TypeError, ValueError) as exc:
            logger.warning(
                "llm_structured_parse_failed model=%s mode=%s duration_ms=%s",
                self.settings.qwen_model,
                log_mode,
                self._duration(started),
            )
            raise AIError(
                "json_parse_failed",
                "模型返回内容不是合法 JSON，结构化输出失败",
                502,
                self._duration(started),
            ) from exc
        try:
            result = model_type.model_validate(data)
        except ValidationError as exc:
            logger.warning(
                "llm_structured_schema_invalid model=%s mode=%s duration_ms=%s",
                self.settings.qwen_model,
                log_mode,
                self._duration(started),
            )
            raise AIError(
                "schema_validation_failed",
                "模型返回 JSON 不符合约定结构，结构化输出失败",
                502,
                self._duration(started),
            ) from exc
        duration = self._duration(started)
        logger.info(
            "llm_request_completed mode=%s model=%s duration_ms=%s",
            log_mode,
            self.settings.qwen_model,
            duration,
        )
        return result, duration

    # ---------- client / auth ----------

    def _client_instance(self) -> Any:
        if self._client is not None:
            return self._client
        if not self.settings.api_key_configured:
            raise AIError(
                "configuration_error",
                "未配置 DASHSCOPE_API_KEY，无法调用模型服务",
                503,
            )
        if not self.settings.base_url_configured:
            raise AIError(
                "configuration_error",
                "未配置 DASHSCOPE_BASE_URL，无法调用模型服务",
                503,
            )
        if "{workspaceid}" in self.settings.dashscope_base_url.lower():
            raise AIError(
                "configuration_error",
                "DASHSCOPE_BASE_URL 仍包含 {WorkspaceId} 占位符，请替换为实际业务空间 ID",
                503,
            )
        parsed = urlparse(self.settings.dashscope_base_url)
        host = (parsed.hostname or "").lower()
        if not parsed.scheme or not parsed.netloc:
            raise AIError(
                "configuration_error",
                "DASHSCOPE_BASE_URL 格式不正确",
                503,
            )
        if host == "api.openai.com" or host.endswith(".openai.com"):
            raise AIError(
                "configuration_error",
                "DASHSCOPE_BASE_URL 不能指向 OpenAI 官方服务",
                503,
            )
        # Windows 系统代理可能让 httpx 使用失效代理并产生 SSL EOF；
        # 本服务访问固定的百炼 Endpoint，默认直连，不继承系统代理环境。
        http_client = httpx.Client(
            trust_env=False,
            timeout=self.settings.ai_request_timeout,
        )
        self._client = OpenAI(
            api_key=self.settings.dashscope_api_key,
            base_url=self.settings.dashscope_base_url,
            timeout=self.settings.ai_request_timeout,
            max_retries=0,
            http_client=http_client,
        )
        return self._client

    # ---------- retry / error mapping ----------

    def _call_with_retry(self, func: Callable[..., Any], **kwargs: Any) -> Any:
        attempts = max(1, int(self.settings.ai_max_retries) + 1)
        started = time.perf_counter()
        for attempt in range(attempts):
            try:
                return func(**kwargs)
            except Exception as exc:  # 分类后统一转为 AIError
                retryable = self._is_retryable(exc)
                if retryable and attempt < attempts - 1:
                    logger.warning(
                        "llm_request_retry attempt=%s error_type=%s duration_ms=%s",
                        attempt + 1,
                        type(exc).__name__,
                        self._duration(started),
                    )
                    time.sleep(0.3 * (attempt + 1))
                    continue
                raise self._map_exception(exc, started) from exc

    @staticmethod
    def _is_retryable(exc: Exception) -> bool:
        if isinstance(exc, (APITimeoutError, APIConnectionError, RateLimitError)):
            return True
        if isinstance(exc, APIStatusError):
            return exc.status_code in (429, 500, 502, 503, 504)
        return False

    def _map_exception(self, exc: Exception, started: float) -> AIError:
        duration = self._duration(started)
        status = getattr(exc, "status_code", None)
        logger.warning(
            "llm_request_failed error_type=%s upstream_status=%s duration_ms=%s",
            type(exc).__name__,
            status,
            duration,
        )
        if isinstance(exc, AuthenticationError):
            return AIError(
                "upstream_auth_failed",
                "模型服务鉴权失败，请检查北京地域 API Key 配置",
                502,
                duration,
            )
        if isinstance(exc, PermissionDeniedError):
            return AIError(
                "upstream_auth_failed",
                "模型服务鉴权失败或当前密钥无模型访问权限",
                502,
                duration,
            )
        if isinstance(exc, RateLimitError):
            return AIError(
                "rate_limited",
                "模型服务限流，请稍后重试",
                429,
                duration,
                retryable=True,
            )
        if isinstance(exc, APITimeoutError):
            return AIError(
                "timeout",
                "模型服务请求超时，请稍后重试",
                504,
                duration,
                retryable=True,
            )
        if isinstance(exc, APIConnectionError):
            return AIError(
                "network_error",
                "无法连接模型服务，请检查 Base URL 和网络",
                502,
                duration,
                retryable=True,
            )
        if isinstance(exc, NotFoundError):
            return AIError(
                "model_unavailable",
                "模型不存在或暂不可用，请检查 QWEN_MODEL 配置",
                502,
                duration,
            )
        if isinstance(exc, BadRequestError):
            return AIError(
                "model_request_rejected",
                "模型服务拒绝了请求，请检查模型名称、Base URL 或结构化输出配置",
                502,
                duration,
            )
        if isinstance(exc, APIStatusError):
            if status == 429:
                return AIError(
                    "rate_limited",
                    "模型服务限流或额度不足，请稍后重试",
                    429,
                    duration,
                    retryable=True,
                )
            return AIError(
                "upstream_error",
                "模型服务暂时不可用",
                502,
                duration,
            )
        return AIError(
            "upstream_error",
            "模型服务暂时不可用",
            502,
            duration,
        )

    # ---------- response parsing ----------

    def _extract_text(self, response: Any, started: float) -> str:
        status = self._field(response, "status")
        incomplete = self._field(response, "incomplete_details")
        if status == "incomplete" or incomplete is not None:
            raise AIError(
                "output_incomplete",
                "模型输出不完整，请重试",
                502,
                self._duration(started),
            )
        refusal = self._find_refusal(response)
        if refusal:
            raise AIError(
                "model_refused",
                "模型拒绝回答该请求",
                422,
                self._duration(started),
            )
        text = self._field(response, "output_text")
        if not isinstance(text, str) or not text.strip():
            raise AIError(
                "output_empty",
                "模型未返回可用文本",
                502,
                self._duration(started),
            )
        return text.strip()

    @staticmethod
    def _field(obj: Any, name: str) -> Any:
        if isinstance(obj, dict):
            return obj.get(name)
        return getattr(obj, name, None)

    def _find_refusal(self, response: Any) -> Optional[str]:
        output = self._field(response, "output") or []
        for item in output:
            for content in self._field(item, "content") or []:
                content_type = self._field(content, "type")
                if content_type == "refusal":
                    refusal = self._field(content, "refusal")
                    if refusal:
                        return str(refusal)
        return None

    @staticmethod
    def _duration(started: float) -> int:
        return max(0, int(round((time.perf_counter() - started) * 1000)))

    @classmethod
    def _strict_schema(cls, schema: Any) -> Any:
        """为百炼 strict 结构化输出补齐 additionalProperties=false。"""
        if isinstance(schema, dict):
            result = {key: cls._strict_schema(value) for key, value in schema.items()}
            if result.get("type") == "object" or "properties" in result:
                result["additionalProperties"] = False
            return result
        if isinstance(schema, list):
            return [cls._strict_schema(item) for item in schema]
        return schema
