from fastapi import FastAPI, HTTPException
from fastapi.responses import StreamingResponse
import json
import logging
import asyncio
from datetime import datetime

from config import settings
from models import ChatRequest, APIListItem
from providers import dispatch
from search import web_search, refine_query_with_model

logging.basicConfig(level=logging.DEBUG, format="%(asctime)s %(levelname)s %(message)s")
logger = logging.getLogger("echo")

app = FastAPI(title="ECHO Backend")


def _get_cfg(api_id: str):
    for cfg in settings.apis:
        if cfg.id == api_id:
            return cfg
    raise HTTPException(status_code=404, detail=f"API '{api_id}' not found")


def _last_user_query(messages: list[dict]) -> str:
    for m in reversed(messages):
        if m.get("role") == "user":
            return m.get("content", "")
    return ""


@app.get("/apis", response_model=list[APIListItem])
def list_apis():
    return [APIListItem(id=c.id, name=c.name, provider=c.provider, model=c.model)
            for c in settings.apis]


@app.post("/chat")
async def chat(req: ChatRequest):
    logger.info(f"chat request api_id={req.api_id} messages={len(req.messages)} web_search={req.web_search}")
    cfg = _get_cfg(req.api_id)
    messages = [m.model_dump() for m in req.messages]

    async def event_stream():
        try:
            if req.web_search:
                query = _last_user_query(messages)
                if not settings.tavily_api_key:
                    logger.warning("web search requested but TAVILY_API_KEY is empty")
                    search_text = "联网搜索已开启，但后端未配置 TAVILY_API_KEY，未执行网页检索。"
                    search_event = json.dumps({"type": "search_result", "content": search_text}, ensure_ascii=False)
                    yield f"data: {search_event}\n\n"
                    messages.insert(0, {
                        "role": "system",
                        "content": search_text,
                    })
                else:
                    raw_query = _last_user_query(messages)
                    refined_query, include_domains = await refine_query_with_model(
                        messages=messages,
                        provider=cfg.provider,
                        api_key=cfg.api_key,
                        base_url=cfg.base_url,
                        model=cfg.model,
                    )
                    query = (refined_query or raw_query).strip()
                    logger.info(f"web search enabled, raw_query={raw_query!r}, refined_query={query!r}, domains={include_domains}")
                    try:
                        search_text = await asyncio.to_thread(web_search, query, settings.tavily_api_key, include_domains)
                        logger.info(f"web search text len={len(search_text)} preview={search_text[:120]!r}")
                        search_event = json.dumps({"type": "search_result", "content": search_text}, ensure_ascii=False)
                        yield f"data: {search_event}\n\n"
                        # 把搜索结果直接拼入最后一条 user 消息，避免长上下文中 system 消息被忽略
                        today = datetime.now().strftime("%Y年%m月%d日")
                        for i in range(len(messages) - 1, -1, -1):
                            if messages[i].get("role") == "user":
                                original = messages[i]["content"]
                                messages[i]["content"] = (
                                    f"[当前日期] {today}\n\n"
                                    f"[联网搜索结果]\n{search_text}\n\n"
                                    f"[用户问题]\n{original}\n\n"
                                    "请直接基于以上搜索结果回答，不要说无法联网。"
                                )
                                break
                    except Exception as e:
                        logger.warning(f"web search failed, fallback to normal chat: {e}")
                        fail_text = f"联网搜索失败，已自动回退到普通回答。错误: {e}"
                        search_event = json.dumps({"type": "search_result", "content": fail_text}, ensure_ascii=False)
                        yield f"data: {search_event}\n\n"

            logger.debug(f"dispatching to provider={cfg.provider} model={cfg.model}")
            gen = await dispatch(cfg, messages)
            chunk_count = 0
            async for chunk in gen:
                chunk_count += 1
                if chunk_count <= 3:
                    logger.debug(f"chunk #{chunk_count}: {repr(chunk[:50])}")
                payload = json.dumps({"type": "delta", "content": chunk}, ensure_ascii=False)
                yield f"data: {payload}\n\n"
            logger.info(f"stream done, total chunks={chunk_count}")
            yield "data: {\"type\": \"done\"}\n\n"
        except Exception as e:
            logger.error(f"stream error: {e}", exc_info=True)
            err = json.dumps({"type": "error", "message": str(e)}, ensure_ascii=False)
            yield f"data: {err}\n\n"

    return StreamingResponse(event_stream(), media_type="text/event-stream")
