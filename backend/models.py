from pydantic import BaseModel
from typing import Literal


class Message(BaseModel):
    role: Literal["user", "assistant", "system"]
    content: str


class ChatRequest(BaseModel):
    api_id: str
    messages: list[Message]
    web_search: bool = False


class APIListItem(BaseModel):
    id: str
    name: str
    provider: str
    model: str
