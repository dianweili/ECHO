from tavily import TavilyClient
import httpx
from datetime import datetime


def should_search(query: str) -> bool:
    text = query.strip().lower()
    if len(text) < 4:
        return False
    keywords = [
        "今天", "最新", "新闻", "实时", "recent", "latest", "news",
        "价格", "股价", "汇率", "天气", "what happened", "now",
    ]
    return any(k in text for k in keywords)


def _is_reference_like(text: str) -> bool:
    t = text.strip().lower()
    triggers = [
        "上面", "刚才", "那个", "再搜", "去搜", "继续搜", "重新搜", "你去搜", "来着",
        "that one", "previous", "search that", "search it again", "again",
    ]
    return any(k in t for k in triggers)


def _fallback_query_from_history(messages: list[dict]) -> str:
    users = []
    for m in messages:
        if m.get("role") == "user":
            c = (m.get("content", "") or "").strip()
            if c:
                users.append(c)
    if not users:
        return ""

    last = users[-1]
    if _is_reference_like(last):
        for cand in reversed(users[:-1]):
            if not _is_reference_like(cand):
                return cand
    return last


async def refine_query_with_model(
    messages: list[dict],
    provider: str,
    api_key: str,
    base_url: str | None,
    model: str,
) -> tuple[str, list[str]]:
    """Returns (refined_query, include_domains)."""
    last_user = _fallback_query_from_history(messages)

    if not last_user:
        return "", []

    if provider != "openai":
        return last_user, []

    today = datetime.now().strftime("%Y年%m月%d日")

    # 使用更多历史上下文：最近 12 条 user + 最近 6 条 assistant（截断）
    user_history = []
    assistant_history = []
    for m in messages:
        role = m.get("role")
        content = (m.get("content", "") or "").strip()
        if not content:
            continue
        if role == "user":
            user_history.append(content)
        elif role == "assistant":
            assistant_history.append(content)

    user_history = user_history[-12:]
    assistant_history = assistant_history[-6:]

    user_block = "\n- ".join(user_history)
    assistant_block = "\n- ".join([a[:240] for a in assistant_history])

    prompt = (
        f"今天的日期是 {today}。\n"
        "你是高级搜索查询改写助手。请根据较长会话上下文，把用户最后一句问题改写成适合网页搜索的一句检索词。\n"
        "要求：\n"
        "1. 只输出一行检索词，不要解释。\n"
        "2. 优先依据用户消息，但可以参考 assistant 的最近回答来补全专有名词与上下文。\n"
        "3. 补全上下文指代（如今天/这个/它）。\n"
        f"4. 若用户使用相对时间（如今天/刚刚），保留相对时间词，不要凭空替换成具体旧日期。今天是 {today}。\n"
        "5. 保留时间约束、地点信息、实体名（人名/公司/型号/版本号）。\n"
        "6. 如果用户指定了特定语言网站（如英文维基百科），必须用该语言输出检索词。\n"
        "7. 不要输出标点以外的多余格式。\n\n"
        "最近用户消息（时间顺序）：\n- " + user_block + "\n\n"
        "最近 assistant 摘要（供参考，可能不完全准确）：\n- " + assistant_block + "\n\n"
        "输出检索词："
    )

    url = (base_url or "https://api.openai.com/v1").rstrip("/") + "/chat/completions"
    payload = {
        "model": model,
        "messages": [
            {"role": "system", "content": "你只输出检索词。"},
            {"role": "user", "content": prompt},
        ],
        "temperature": 0,
        "max_tokens": 64,
        "stream": False,
    }
    headers = {
        "Authorization": f"Bearer {api_key}",
        "Content-Type": "application/json",
    }

    try:
        async with httpx.AsyncClient(timeout=20) as client:
            resp = await client.post(url, json=payload, headers=headers)
            if resp.status_code != 200:
                return last_user, []
            data = resp.json()
            refined = (data.get("choices", [{}])[0].get("message", {}).get("content", "") or "").strip()
            refined = refined or last_user
    except Exception:
        return last_user, []

    # 检测用户是否指定了特定域名
    combined = (last_user + " " + "\n".join(user_history)).lower()
    include_domains: list[str] = []
    if any(k in combined for k in ["英文维基", "english wikipedia", "en.wikipedia", "wikipedia english"]):
        include_domains = ["en.wikipedia.org"]
    elif any(k in combined for k in ["中文维基", "chinese wikipedia", "zh.wikipedia"]):
        include_domains = ["zh.wikipedia.org"]

    return refined, include_domains


def web_search(query: str, api_key: str, include_domains: list[str] | None = None) -> str:
    client = TavilyClient(api_key=api_key)
    kwargs: dict = {"query": query, "max_results": 3}
    if include_domains:
        kwargs["include_domains"] = include_domains
    result = client.search(**kwargs)
    items = result.get("results", []) or []
    answer = (result.get("answer", "") or "").strip()

    if not items and answer:
        return f"以下是联网搜索总结（供回答参考）：\n{answer}"[:2400]

    if not items:
        return "未检索到有效网页结果。"

    lines = ["以下是联网搜索结果（供回答参考）："]
    if answer:
        lines.append(f"搜索总结: {answer[:300]}")

    for i, item in enumerate(items, start=1):
        title = (item.get("title", "") or "").strip()[:120]
        url = (item.get("url", "") or "").strip()
        content = (item.get("content", "") or "").strip().replace("\n", " ")
        content = content[:320]
        lines.append(f"{i}. {title}\nURL: {url}\n摘要: {content}")
    return "\n\n".join(lines)[:2400]
