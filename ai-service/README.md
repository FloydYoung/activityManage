# ActivityManage AI Service

高校学生活动管理系统的独立 AI 服务。提供百炼通义千问连通性、文本生成和 JSON Schema 结构化输出能力。

## 1. 环境要求

- Python 3.9.5（当前开发/运行基准；兼容 Python 3.9.x）
- 可访问阿里云百炼华北2（北京）Endpoint
- 阿里云百炼 API Key（北京地域）
- 百炼业务空间 WorkspaceId

> 本项目以 **Python 3.9.5** 作为开发、测试和运行基准。依赖版本已在 `requirements.txt` 中固定为经 3.9.5 实测可用的版本，请勿自行升级到未验证的大版本。

## 2. 安装依赖

在 `ai-service/` 目录执行：

```bash
python -m venv .venv
# Windows
.venv\Scripts\activate
# Linux / macOS
# source .venv/bin/activate

python -m pip install -r requirements.txt
# 如需完全复现 Python 3.9.5 实测环境（含传递依赖）：
# python -m pip install -r requirements-lock.txt
```

依赖版本固定为：FastAPI 0.125.0、Uvicorn 0.39.0、OpenAI Python SDK 1.109.1、Pydantic 2.5.3、python-dotenv 1.0.0、pytest 8.4.2、httpx 0.28.1。

## 3. 开通阿里云百炼与模型服务

1. 登录阿里云百炼控制台。
2. 进入模型服务 / 模型广场，确认可使用 `qwen3.8-max` 对应的通义千问模型。
3. 确保模型服务地域为**华北2（北京）**，后续 API Key 也必须从该地域创建。
4. 如控制台要求，先开通模型服务并确认账户额度/计费状态。

官方参考：

- 百炼模型服务概览：https://www.alibabacloud.com/help/zh/model-studio/what-is-model-studio
- SDK 安装：https://www.alibabacloud.com/help/zh/model-studio/install-sdk/
- Responses API：https://help.aliyun.com/zh/model-studio/qwen-api-via-openai-responses
- 结构化输出：https://help.aliyun.com/zh/model-studio/qwen-structured-output

## 4. 获取北京地域 API Key

1. 在百炼控制台进入 API-KEY 管理。
2. 选择**华北2（北京）**地域创建 API Key。
3. 不要把 Key 写入源码、README、聊天记录或 Git。
4. API Key 只保存到本机 `ai-service/.env`。

## 5. 获取 WorkspaceId

1. 在百炼控制台进入业务空间管理。
2. 复制当前业务空间 ID。
3. 将 `.env` 中 `DASHSCOPE_BASE_URL` 的 `{WorkspaceId}` 替换为该 ID：

```text
https://<你的WorkspaceId>.cn-beijing.maas.aliyuncs.com/compatible-mode/v1
```

不要把真实 WorkspaceId 或 API Key 提交到仓库。

## 6. 配置 .env

```bash
cp .env.example .env
```

Windows 可使用：

```powershell
Copy-Item .env.example .env
```

编辑 `ai-service/.env`：

| 变量 | 必填 | 说明 |
|---|---|---|
| `APP_NAME` | 否 | 服务名称 |
| `APP_ENV` | 否 | development / production |
| `APP_HOST` | 否 | 默认 `127.0.0.1` |
| `APP_PORT` | 否 | 默认 `8001` |
| `DASHSCOPE_API_KEY` | 模型调用必填 | 北京地域百炼 API Key |
| `DASHSCOPE_BASE_URL` | 模型调用必填 | 百炼兼容接口 Endpoint，必须替换 WorkspaceId |
| `QWEN_MODEL` | 否 | 默认 `qwen3.8-max` |
| `AI_REQUEST_TIMEOUT` | 否 | 默认 300 秒；完整活动策划可能耗时较长 |
| `AI_SERVICE_TOKEN` | 否 | 预留 Spring Boot 服务间 Token；为空不启用 |
| `AI_MAX_RETRIES` | 否 | 可重试错误的有限重试次数，默认 1 |

`.env` 已被 `ai-service/.gitignore` 忽略。未配置 API Key 时服务仍可启动，健康检查返回 `api_key_configured=false`，模型接口返回明确的配置错误。

## 7. 启动服务

在 `ai-service/` 目录：

```bash
python -m app.main
```

或：

```bash
uvicorn app.main:app --host 127.0.0.1 --port 8001
```

默认只监听 `127.0.0.1`，不要直接暴露到公网。

## 8. 健康检查

```bash
curl http://127.0.0.1:8001/api/v1/ai/health
```

示例：

```json
{
  "service": "ActivityManage AI Service",
  "status": "UP",
  "model": "qwen3.8-max",
  "api_key_configured": true,
  "base_url_configured": true,
  "environment": "development"
}
```

健康检查不调用模型，不消耗额度；`status=UP` 不代表上游模型一定可用。

## 9. 测试普通文本生成

```bash
curl -X POST http://127.0.0.1:8001/api/v1/ai/test-generation \
  -H "Content-Type: application/json" \
  -d '{"prompt":"请用中文介绍你自己，并说明你可以帮助高校活动管理系统完成哪些工作。"}'
```

成功返回 `success`、`model`、`content`、`duration_ms`。

## 10. 测试结构化输出

```bash
curl -X POST http://127.0.0.1:8001/api/v1/ai/test-structured-generation \
  -H "Content-Type: application/json" \
  -d '{"topic":"大学生网络安全知识宣传活动"}'
```

输出结构：

```json
{
  "success": true,
  "model": "qwen3.8-max",
  "content": {
    "activity_name": "活动名称",
    "activity_goal": "活动目标",
    "activity_description": "活动简介",
    "activity_process": ["活动环节一", "活动环节二", "活动环节三"]
  },
  "duration_ms": 1234
}
```

结构化输出使用 Responses API 的 `text.format` JSON Schema + `strict=true`，并通过 Pydantic `ActivityPlan` 再做一次结构校验。普通文本不会被强行当作 JSON。

## 11. 运行单元测试

```bash
python -m pytest -q
```

单元测试全部使用 Mock，不访问百炼、不消耗额度。覆盖配置缺失、健康检查、文本生成、结构化输出、Pydantic 校验、超时、网络、鉴权、限流、模型不可用、拒绝回答、输出不完整、JSON 解析和 Schema 校验。

## 12. 真实 API 测试

真实调用默认跳过。确认 `.env` 已配置真实北京地域 Key/Base URL 后，显式开启：

```bash
# Linux / macOS
RUN_REAL_AI_TEST=1 python -m pytest tests/test_real_api.py -q
```

```powershell
# Windows PowerShell
$env:RUN_REAL_AI_TEST="1"
python -m pytest tests/test_real_api.py -q
Remove-Item Env:RUN_REAL_AI_TEST
```

真实测试会调用 `qwen3.8-max` 并消耗额度，建议只在需要验证连通性时单独执行。

## 13. 常见错误

| HTTP / code | 含义 | 处理 |
|---|---|---|
| 503 `configuration_error` | 未配置 API Key 或 Base URL | 检查 `.env`，确认使用北京地域配置 |
| 502 `upstream_auth_failed` | API Key 无效或权限不足 | 重新创建北京地域 Key，确认业务空间和模型权限 |
| 429 `rate_limited` | 限流或额度不足 | 稍后重试，检查百炼额度/计费 |
| 504 `timeout` | 请求超时 | 检查网络或适当提高 `AI_REQUEST_TIMEOUT` |
| 502 `network_error` | 无法连接 Endpoint | 检查 Base URL、DNS、网络和代理 |
| 502 `model_unavailable` | 模型不存在/不可用 | 检查 `QWEN_MODEL` 和模型开通状态 |
| 502 `model_request_rejected` | 请求被模型服务拒绝 | 检查模型名、Endpoint、JSON Schema 配置 |
| 422 `model_refused` | 模型拒绝回答 | 调整提示词，不要伪装成成功结果 |
| 502 `output_incomplete` / `output_empty` | 输出不完整或为空 | 重试或检查模型可用性 |
| 502 `json_parse_failed` | 模型没有返回合法 JSON | 不要降级为普通文本；检查结构化输出能力 |
| 502 `schema_validation_failed` | JSON 不符合约定结构 | 检查模型输出/ Schema |
| 401 `unauthorized` | 服务间 Token 不匹配 | 检查 `AI_SERVICE_TOKEN` 和请求头 `X-AI-Service-Token` |

服务不会把 API Key、认证请求头、供应商原始错误体或内部堆栈返回给调用方。

## 安全边界

- AI 服务只监听本地 `127.0.0.1`。
- 前端（Vue3 / 微信小程序）不得保存或直接调用 API Key。
- AI 服务不连接 MySQL，不修改业务数据。
- Spring Boot 后续调用时应由服务端携带 `X-AI-Service-Token`（如启用）。
- 本阶段不引入 Redis、消息队列、向量数据库、RAG、本地大模型或模型微调。
