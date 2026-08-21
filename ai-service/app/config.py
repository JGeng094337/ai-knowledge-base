"""
配置管理模块。

这个文件集中读取 .env 和环境变量，避免把 API Key 写死在代码里。

KNOWLEDGE_POINT: 环境变量配置 - 密钥、模型名、外部服务地址应从 .env 读取。
"""

import os
from dataclasses import dataclass

from app.exceptions import ConfigurationException


def _load_dotenv_if_available() -> None:
    """如果安装了 python-dotenv，就加载 .env；没安装时给出清晰错误。"""

    try:
        from dotenv import load_dotenv
    except ImportError as exc:
        raise ConfigurationException("缺少 python-dotenv 依赖，请先执行 pip install -r requirements.txt") from exc
    load_dotenv()


@dataclass(frozen=True)
class Settings:
    """AI 服务配置对象。"""

    deepseek_api_key: str | None
    deepseek_base_url: str
    llm_model: str
    chroma_persist_dir: str

    def require_api_key(self) -> str:
        """获取 API Key；如果没有配置，则抛出清晰错误。"""

        if not self.deepseek_api_key:
            raise ConfigurationException("缺少 DEEPSEEK_API_KEY，请在 ai-service/.env 中配置")
        return self.deepseek_api_key


def get_settings() -> Settings:
    """读取当前配置。"""

    _load_dotenv_if_available()
    return Settings(
        deepseek_api_key=os.getenv("DEEPSEEK_API_KEY"),
        deepseek_base_url=os.getenv("DEEPSEEK_BASE_URL", "https://api.deepseek.com"),
        llm_model=os.getenv("LLM_MODEL", "deepseek-v4-flash"),
        chroma_persist_dir=os.getenv("CHROMA_PERSIST_DIR", "./chroma_data"),
    )

