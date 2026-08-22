"""Agent HTTP 接口的数据契约。"""

from datetime import datetime
from typing import Literal

from pydantic import BaseModel, Field


class AgentMessage(BaseModel):
    """一条可信对话消息。"""

    role: Literal["system", "user", "assistant"]
    content: str = Field(..., min_length=1, max_length=20_000)


class Reference(BaseModel):
    """RAG 检索引用。"""

    content: str
    score: float
    metadata: dict = Field(default_factory=dict)


class AgentChatRequest(BaseModel):
    """Java 传给 Python Agent 的完整、有界对话上下文。"""

    messages: list[AgentMessage] = Field(..., min_length=1, max_length=21)
    kb_id: int | None = Field(default=None, ge=1)


class AgentChatResponse(BaseModel):
    """Python Agent 返回给 Java 的一次回答。"""

    answer: str
    model: str
    source: Literal["llm", "rag"]
    references: list[Reference] = Field(default_factory=list)
    timestamp: datetime
