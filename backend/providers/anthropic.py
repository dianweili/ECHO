from typing import AsyncIterator
import httpx
import json


async def stream_chat(api_key: str, base_url: str, model: str,
                      messages: list[dict]) -> AsyncIterator[str]:
    url = (base_url or "https://api.anthropic.com") + "/v1/messages"
    # Separate system message from conversation turns
    system_content = ""
    turns = []
    for m in messages:
        if m["role"] == "system":
            system_content = m["content"]
        else:
            turns.append(m)

    payload: dict = {
        "model": model,
        "max_tokens": 4096,
        "messages": turns,
        "stream": True,
    }
    if system_content:
        payload["system"] = system_content

    headers = {
        "x-api-key": api_key,
        "anthropic-version": "2023-06-01",
        "Content-Type": "application/json",
    }
    async with httpx.AsyncClient(timeout=120) as client:
        async with client.stream("POST", url, json=payload, headers=headers) as resp:
            if resp.status_code != 200:
                body = await resp.aread()
                raise RuntimeError(body.decode())
            async for line in resp.aiter_lines():
                if not line.startswith("data:"):
                    continue
                data = line[5:].strip()
                event = json.loads(data)
                if event.get("type") == "content_block_delta":
                    delta = event.get("delta", {}).get("text", "")
                    if delta:
                        yield delta
