"""
DeepSeek/OpenAI 兼容 LLM 客户端。

这个模块只负责一件事：把 messages 发给大模型 API，并返回模型回答。

KNOWLEDGE_POINT: LLM API 调用 - messages 通常由 system/user/assistant 多轮消息组成。
"""

from collections.abc import Generator
import logging
import time

from app.config import get_settings
from app.exceptions import AIServiceException, LLMAPIException


logger = logging.getLogger(__name__)


class LLMClient:
    """封装 DeepSeek OpenAI-compatible Chat API。"""

    def __init__(self) -> None:
        self.settings = get_settings()
        self.model_name = self.settings.llm_model

    def _client(self):
        """懒加载 OpenAI SDK，避免缺依赖时连 /health 都无法启动。"""

        try:
            from openai import OpenAI
        except ImportError as exc:
            raise LLMAPIException("缺少 openai 依赖，请先执行 pip install -r requirements.txt") from exc
        return OpenAI(api_key=self.settings.require_api_key(), base_url=self.settings.deepseek_base_url)

    def chat(self, messages: list[dict[str, str]]) -> str:
        """
        非流式聊天调用。

        参数：
        - messages：OpenAI 格式消息列表，例如：
          [{"role": "user", "content": "你好"}]

        返回：
        - str：模型生成的完整回答。
        """

        started = time.perf_counter()
        try:
            response = self._client().chat.completions.create(
                model=self.model_name,
                messages=messages,
                temperature=0.2,
            )
            content = response.choices[0].message.content
            if not content or not content.strip():
                raise LLMAPIException("大模型返回空内容")
            return content
        except AIServiceException:
            raise
        except Exception as exc:
            raise LLMAPIException("LLM API调用失败") from exc
        finally:
            logger.info(
                "LLM阶段完成，阶段=%s，耗时毫秒=%.2f",
                "llm_non_stream_total",
                (time.perf_counter() - started) * 1000,
            )

    def chat_stream(self, messages: list[dict[str, str]]) -> Generator[str, None, None]:
        """
        流式聊天调用，为后续 SSE 做准备。

        当前里程碑先保留能力，不在接口中启用。
        """

        started = time.perf_counter()
        first_event_logged = False
        try:
            stream = self._client().chat.completions.create(
                model=self.model_name,
                messages=messages,
                temperature=0.2,
                stream=True,
            )
            for event in stream:
                if not first_event_logged:
                    logger.info(
                        "LLM阶段完成，阶段=%s，耗时毫秒=%.2f",
                        "llm_stream_first_event",
                        (time.perf_counter() - started) * 1000,
                    )
                    first_event_logged = True
                delta = event.choices[0].delta.content
                if delta:
                    yield delta
        except AIServiceException:
            raise
        except Exception as exc:
            raise LLMAPIException("LLM流式调用失败") from exc
        finally:
            logger.info(
                "LLM阶段完成，阶段=%s，耗时毫秒=%.2f",
                "llm_stream_total",
                (time.perf_counter() - started) * 1000,
            )

