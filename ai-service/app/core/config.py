"""AI 服务配置：全部敏感配置和模型参数来自环境变量 / .env。"""

from __future__ import annotations

import os
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path
from typing import Optional

from dotenv import load_dotenv

BASE_DIR = Path(__file__).resolve().parents[2]
ENV_FILE = BASE_DIR / ".env"
# 只在进程启动时加载 .env；已存在的环境变量优先，不会被 .env 覆盖。
load_dotenv(dotenv_path=ENV_FILE, override=False)


def _env_int(name: str, default: int, minimum: int = 1) -> int:
    raw = os.getenv(name)
    if raw is None or not str(raw).strip():
        return default
    try:
        value = int(str(raw).strip())
    except ValueError:
        return default
    return value if value >= minimum else default


@dataclass(frozen=True)
class Settings:
    app_name: str = "ActivityManage AI Service"
    app_env: str = "development"
    app_host: str = "127.0.0.1"
    app_port: int = 8001

    dashscope_api_key: str = ""
    dashscope_base_url: str = ""
    qwen_model: str = "qwen3.8-max"
    ai_request_timeout: int = 300
    # 预留 Spring Boot 服务间认证；为空时不启用（本地开发）。
    ai_service_token: str = ""
    ai_max_retries: int = 1

    @property
    def api_key_configured(self) -> bool:
        return bool(self.dashscope_api_key.strip())

    @property
    def base_url_configured(self) -> bool:
        value = self.dashscope_base_url.strip()
        return bool(value) and "{workspaceid}" not in value.lower()

    @property
    def service_token_configured(self) -> bool:
        return bool(self.ai_service_token.strip())

    @classmethod
    def from_env(cls) -> "Settings":
        return cls(
            app_name=os.getenv("APP_NAME", cls.app_name),
            app_env=os.getenv("APP_ENV", cls.app_env),
            app_host=os.getenv("APP_HOST", cls.app_host),
            app_port=_env_int("APP_PORT", cls.app_port),
            dashscope_api_key=os.getenv("DASHSCOPE_API_KEY", "").strip(),
            dashscope_base_url=os.getenv("DASHSCOPE_BASE_URL", "").strip(),
            qwen_model=os.getenv("QWEN_MODEL", cls.qwen_model).strip() or cls.qwen_model,
            ai_request_timeout=_env_int("AI_REQUEST_TIMEOUT", cls.ai_request_timeout),
            ai_service_token=os.getenv("AI_SERVICE_TOKEN", "").strip(),
            ai_max_retries=_env_int("AI_MAX_RETRIES", cls.ai_max_retries, minimum=0),
        )


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    return Settings.from_env()


def clear_settings_cache() -> None:
    """测试辅助：环境变量变化后重新读取配置。"""
    get_settings.cache_clear()
