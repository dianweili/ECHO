from pydantic_settings import BaseSettings
from pydantic import BaseModel
from typing import Optional


class APIConfig(BaseModel):
    id: str
    name: str
    provider: str          # openai | anthropic | gemini
    api_key: str
    base_url: Optional[str] = None
    model: str
    context_limit: int = 4096  # token threshold to trigger summarization


class Settings(BaseSettings):
    apis: list[APIConfig] = []
    host: str = "0.0.0.0"
    port: int = 8000
    tavily_api_key: str = ""

    model_config = {"env_file": ".env", "env_file_encoding": "utf-8"}


def load_settings() -> Settings:
    import json, os
    settings = Settings()
    config_path = os.path.join(os.path.dirname(__file__), "apis.json")
    if os.path.exists(config_path):
        with open(config_path) as f:
            data = json.load(f)
        settings.apis = [APIConfig(**item) for item in data]
    return settings


settings = load_settings()
