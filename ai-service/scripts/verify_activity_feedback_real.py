"""手动运行的真实模型验证脚本：AI 活动反馈分析。

用途：
- 使用 10 条虚构评价直接调用现有 FastAPI 结构化分析接口。
- 不查询数据库、不写入数据库、不依赖活动/学生/负责人账号。

运行（需要用户主动执行）：
    ai-service/.venv/Scripts/python.exe ai-service/scripts/verify_activity_feedback_real.py

可选环境变量：
- AI_SERVICE_BASE_URL：默认 http://127.0.0.1:8001
- AI_SERVICE_TOKEN：AI 服务配置了服务间 Token 时提供；脚本不会打印该值。

注意：不要在普通自动化测试中运行本脚本，它会调用真实 qwen3.8-max 模型。
"""

from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request

BASE_URL = os.getenv("AI_SERVICE_BASE_URL", "http://127.0.0.1:8001").rstrip("/")
SERVICE_TOKEN = os.getenv("AI_SERVICE_TOKEN", "")

REQUIRED_TEXT_FIELDS = (
    "overall_summary",
    "satisfaction_analysis",
    "organization_feedback",
    "content_feedback",
    "limitations",
)
REQUIRED_LIST_FIELDS = (
    "strengths",
    "problems",
    "improvement_suggestions",
    "positive_feedback",
    "negative_feedback",
)

MOCK_EVALUATIONS = [
    (5, "讲师讲解清晰"),
    (5, "活动内容实用"),
    (5, "现场组织有序"),
    (5, "希望提供活动讲义"),
    (5, "对活动整体比较满意"),
    (4, "互动环节较少"),
    (4, "希望增加现场互动"),
    (3, "活动时间安排较紧"),
    (3, "部分内容节奏较快"),
    (2, "希望优化时间分配"),
]


def build_payload() -> dict:
    counts = {rating: 0 for rating in range(1, 6)}
    texts = []
    for rating, text in MOCK_EVALUATIONS:
        counts[rating] += 1
        texts.append(text)
    total = len(MOCK_EVALUATIONS)
    distribution = [
        {
            "rating": rating,
            "count": counts[rating],
            "percentage": round(counts[rating] * 100 / total, 1),
        }
        for rating in range(1, 6)
    ]
    return {
        "activity_name": "AI 活动反馈分析模拟验证",
        "activity_type": "模拟活动",
        "total_evaluations": total,
        "average_rating": 4.1,
        "text_evaluation_count": len(texts),
        "rating_distribution": distribution,
        "feedback_texts": texts,
    }


def call_ai(payload: dict) -> dict:
    request = urllib.request.Request(
        BASE_URL + "/api/v1/ai/activity-feedback-analysis",
        data=json.dumps(payload, ensure_ascii=False).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    if SERVICE_TOKEN:
        # 不输出 Token，只用于服务间认证。
        request.add_header("X-AI-Service-Token", SERVICE_TOKEN)
    try:
        with urllib.request.urlopen(request, timeout=120) as response:
            return json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as error:
        body = error.read().decode("utf-8", errors="replace")
        try:
            parsed = json.loads(body)
            message = (parsed.get("error") or {}).get("message") or parsed.get("message") or body
            code = (parsed.get("error") or {}).get("code") or parsed.get("code") or error.code
        except ValueError:
            message, code = body, error.code
        raise RuntimeError("AI 服务调用失败：code=%s message=%s" % (code, message)) from error


def validate_result(result: dict) -> None:
    if not result.get("success"):
        raise RuntimeError("AI 返回 success=false")
    content = result.get("content")
    if not isinstance(content, dict):
        raise RuntimeError("AI 返回 content 不是对象")
    missing_text = [name for name in REQUIRED_TEXT_FIELDS
                    if not isinstance(content.get(name), str) or not content.get(name).strip()]
    if missing_text:
        raise RuntimeError("缺少文本字段：" + "、".join(missing_text))
    missing_list = [name for name in REQUIRED_LIST_FIELDS
                    if not isinstance(content.get(name), list)]
    if missing_list:
        raise RuntimeError("缺少列表字段：" + "、".join(missing_list))
    if "10" not in content["limitations"] and "样本" not in content["limitations"]:
        print("提示：limitations 未明确提及 10 条样本，请人工复核。", file=sys.stderr)


def main() -> int:
    payload = build_payload()
    print("模拟评价数量：", payload["total_evaluations"])
    print("模拟平均评分：", payload["average_rating"])
    print("评分分布：", json.dumps(payload["rating_distribution"], ensure_ascii=False))
    print("正在调用真实 qwen3.8-max 模型，请稍候……")
    result = call_ai(payload)
    validate_result(result)
    print("结构化分析结果：")
    print(json.dumps(result, ensure_ascii=False, indent=2))
    print("说明：以上评价为脚本内存中的虚构数据，未写入数据库。")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:  # 不输出请求头、Token 或 API Key
        print("验证失败：", exc, file=sys.stderr)
        raise SystemExit(1)
