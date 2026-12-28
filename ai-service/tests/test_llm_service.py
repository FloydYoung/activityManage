import json

import httpx
import pytest
from openai import (
    APIConnectionError,
    APITimeoutError,
    APIStatusError,
    AuthenticationError,
    BadRequestError,
    NotFoundError,
    RateLimitError,
)

from app.core.config import Settings
from app.core.errors import AIError
from app.services.llm_service import LLMService


class FakeResponse:
    def __init__(self, output_text="", status="completed", output=None, incomplete_details=None):
        self.output_text = output_text
        self.status = status
        self.output = output or []
        self.incomplete_details = incomplete_details


class FakeResponses:
    def __init__(self, result=None, error=None):
        self.result = result
        self.error = error
        self.calls = []
        self.last_kwargs = None

    def create(self, **kwargs):
        self.calls.append(kwargs)
        self.last_kwargs = kwargs
        if self.error is not None:
            raise self.error
        return self.result


class FakeClient:
    def __init__(self, result=None, error=None):
        self.responses = FakeResponses(result=result, error=error)


def make_settings(**overrides):
    values = {
        "dashscope_api_key": "test-key",
        "dashscope_base_url": "https://workspace.cn-beijing.maas.aliyuncs.com/compatible-mode/v1",
        "qwen_model": "qwen3.8-max",
        "ai_request_timeout": 5,
        "ai_max_retries": 0,
    }
    values.update(overrides)
    return Settings(**values)


def test_text_generation_uses_configured_client_and_model():
    fake = FakeClient(result=FakeResponse(output_text="你好，我是通义千问"))
    service = LLMService(make_settings(), client=fake)
    content, duration = service.generate_text("介绍你自己")
    assert content == "你好，我是通义千问"
    assert duration >= 0
    assert fake.responses.last_kwargs["model"] == "qwen3.8-max"
    assert fake.responses.last_kwargs["input"] == "介绍你自己"
    assert fake.responses.last_kwargs["timeout"] == 5


def test_structured_output_uses_json_schema_strict():
    plan = {
        "activity_name": "网络安全宣传",
        "activity_goal": "提高安全意识",
        "activity_description": "校园宣传活动",
        "activity_process": ["开场", "讲座", "问答"],
    }
    fake = FakeClient(result=FakeResponse(output_text=json.dumps(plan, ensure_ascii=False)))
    service = LLMService(make_settings(), client=fake)
    result, duration = service.generate_structured("大学生网络安全知识宣传活动")
    assert result.activity_name == "网络安全宣传"
    assert result.activity_process == ["开场", "讲座", "问答"]
    assert duration >= 0
    text_config = fake.responses.last_kwargs["text"]
    assert text_config["format"]["type"] == "json_schema"
    assert text_config["format"]["strict"] is True
    assert text_config["format"]["schema"]["additionalProperties"] is False


def test_missing_api_key_is_configuration_error():
    service = LLMService(make_settings(dashscope_api_key=""))
    with pytest.raises(AIError) as exc:
        service.generate_text("hello")
    assert exc.value.code == "configuration_error"
    assert exc.value.status_code == 503


def test_missing_base_url_is_configuration_error():
    service = LLMService(make_settings(dashscope_base_url=""))
    with pytest.raises(AIError) as exc:
        service.generate_text("hello")
    assert exc.value.code == "configuration_error"


def test_openai_official_endpoint_is_rejected():
    service = LLMService(make_settings(dashscope_base_url="https://api.openai.com/v1"))
    with pytest.raises(AIError) as exc:
        service.generate_text("hello")
    assert exc.value.code == "configuration_error"


def _http_error(cls, status_code, message="upstream error"):
    request = httpx.Request(
        "POST",
        "https://workspace.cn-beijing.maas.aliyuncs.com/compatible-mode/v1/responses",
    )
    response = httpx.Response(status_code, request=request)
    if cls is APITimeoutError:
        return APITimeoutError(request=request)
    if cls is APIConnectionError:
        return APIConnectionError(request=request)
    return cls(message, response=response, body=None)


@pytest.mark.parametrize(
    "error, expected_code, expected_status",
    [
        (_http_error(AuthenticationError, 401), "upstream_auth_failed", 502),
        (_http_error(RateLimitError, 429), "rate_limited", 429),
        (_http_error(APITimeoutError, 408), "timeout", 504),
        (_http_error(APIConnectionError, 503), "network_error", 502),
        (_http_error(NotFoundError, 404), "model_unavailable", 502),
        (_http_error(BadRequestError, 400), "model_request_rejected", 502),
        (_http_error(APIStatusError, 500), "upstream_error", 502),
    ],
)
def test_upstream_errors_are_mapped(error, expected_code, expected_status):
    fake = FakeClient(error=error)
    service = LLMService(make_settings(), client=fake)
    with pytest.raises(AIError) as exc:
        service.generate_text("hello")
    assert exc.value.code == expected_code
    assert exc.value.status_code == expected_status


def test_retry_is_limited_for_retryable_errors(monkeypatch):
    monkeypatch.setattr("app.services.llm_service.time.sleep", lambda _: None)
    fake = FakeClient(error=_http_error(APITimeoutError, 408))
    service = LLMService(make_settings(ai_max_retries=1), client=fake)
    with pytest.raises(AIError) as exc:
        service.generate_text("hello")
    assert exc.value.code == "timeout"
    assert len(fake.responses.calls) == 2


def test_auth_error_is_not_retried():
    fake = FakeClient(error=_http_error(AuthenticationError, 401))
    service = LLMService(make_settings(ai_max_retries=2), client=fake)
    with pytest.raises(AIError):
        service.generate_text("hello")
    assert len(fake.responses.calls) == 1


def test_model_refusal_is_reported():
    result = FakeResponse(
        output_text="",
        output=[{"content": [{"type": "refusal", "refusal": "我不能回答"}]}],
    )
    service = LLMService(make_settings(), client=FakeClient(result=result))
    with pytest.raises(AIError) as exc:
        service.generate_text("hello")
    assert exc.value.code == "model_refused"
    assert exc.value.status_code == 422


def test_incomplete_output_is_reported():
    result = FakeResponse(
        output_text="部分内容",
        status="incomplete",
        incomplete_details={"reason": "max_output_tokens"},
    )
    service = LLMService(make_settings(), client=FakeClient(result=result))
    with pytest.raises(AIError) as exc:
        service.generate_text("hello")
    assert exc.value.code == "output_incomplete"


def test_empty_output_is_reported():
    service = LLMService(make_settings(), client=FakeClient(result=FakeResponse(output_text="")))
    with pytest.raises(AIError) as exc:
        service.generate_text("hello")
    assert exc.value.code == "output_empty"


def test_json_parse_failure_is_not_treated_as_valid_json():
    service = LLMService(
        make_settings(),
        client=FakeClient(result=FakeResponse(output_text="不是 JSON")),
    )
    with pytest.raises(AIError) as exc:
        service.generate_structured("主题")
    assert exc.value.code == "json_parse_failed"


def test_schema_validation_failure_is_reported():
    bad = json.dumps({"activity_name": "只有名称"})
    service = LLMService(
        make_settings(),
        client=FakeClient(result=FakeResponse(output_text=bad)),
    )
    with pytest.raises(AIError) as exc:
        service.generate_structured("主题")
    assert exc.value.code == "schema_validation_failed"
