from typing import AsyncIterator
import httpx
import json
import asyncio


async def stream_chat(api_key: str, base_url: str, model: str,
                      messages: list[dict]) -> AsyncIterator[str]:
    # Convert to Gemini contents format
    contents = []
    system_instruction = None
    for m in messages:
        if m["role"] == "system":
            system_instruction = {"parts": [{"text": m["content"]}]}
        else:
            role = "user" if m["role"] == "user" else "model"
            contents.append({"role": role, "parts": [{"text": m["content"]}]})

    base = (base_url or "https://generativelanguage.googleapis.com").rstrip("/")
    url = f"{base}/v1beta/models/{model}:streamGenerateContent?alt=sse"

    payload: dict = {"contents": contents}
    if system_instruction:
        payload["systemInstruction"] = system_instruction

    headers = {
        "Content-Type": "application/json",
        "x-goog-api-key": api_key,
        "Authorization": f"Bearer {api_key}",
    }

    last_err: Exception | None = None
    for attempt in range(3):
        try:
            async with httpx.AsyncClient(timeout=120, http2=False) as client:
                async with client.stream("POST", url, json=payload, headers=headers) as resp:
                    if resp.status_code != 200:
                        body = await resp.aread()
                        raise RuntimeError(body.decode())
                    async for line in resp.aiter_lines():
                        if not line.startswith("data:"):
                            continue
                        data = line[5:].strip()
                        if not data:
                            continue
                        chunk = json.loads(data)
                        try:
                            text = chunk["candidates"][0]["content"]["parts"][0]["text"]
                            if text:
                                yield text
                        except (KeyError, IndexError):
                            pass
            return
        except (httpx.ConnectError, httpx.ReadTimeout, httpx.WriteTimeout) as e:
            last_err = e
            if attempt < 2:
                await asyncio.sleep(0.6 * (attempt + 1))
                continue
            raise RuntimeError(f"Gemini upstream network error after retries: {e}") from e

    if last_err:
        raise RuntimeError(f"Gemini upstream network error: {last_err}")