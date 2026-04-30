from providers import openai, anthropic, gemini
from config import APIConfig
from typing import AsyncIterator


PROVIDER_MAP = {
    "openai": openai.stream_chat,
    "anthropic": anthropic.stream_chat,
    "gemini": gemini.stream_chat,
}


async def dispatch(cfg: APIConfig, messages: list[dict]) -> AsyncIterator[str]:
    fn = PROVIDER_MAP.get(cfg.provider)
    if fn is None:
        raise ValueError(f"Unknown provider: {cfg.provider}")
    return fn(cfg.api_key, cfg.base_url or "", cfg.model, messages)
