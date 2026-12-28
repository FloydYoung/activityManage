"""统一的 AI 服务异常类型。

面向调用方的 message 只包含受控文案，绝不拼接底层请求头、API Key 或供应商原始响应。
"""

from __future__ import annotations

from typing import Optional


class AIError(Exception):
    """可安全返回给调用方的业务/上游异常。"""

    def __init__(
        self,
        code: str,
        message: str,
        status_code: int = 502,
        duration_ms: Optional[int] = None,
        retryable: bool = False,
    ) -> None:
        super().__init__(message)
        self.code = code
        self.message = message
        self.status_code = status_code
        self.duration_ms = duration_ms
        self.retryable = retryable
