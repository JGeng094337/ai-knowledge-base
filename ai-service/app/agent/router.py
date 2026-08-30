"""把编译后的 LangGraph 暴露为内部 HTTP API。"""

import json
import logging
from datetime import datetime, timezone

from fastapi import APIRouter
from fastapi.responses import StreamingResponse

from app.agent.graph import AgentState, get_compiled_graph
from app.agent.schemas import AgentChatRequest, AgentChatResponse, Reference
from app.llm.client import LLMClient


router = APIRouter()
logger = logging.getLogger(__name__)


def _state(request: AgentChatRequest, *, streaming: bool) -> AgentState:
    return {
        "messages": [item.model_dump() for item in request.messages],
        "kb_id": request.kb_id,
        "context": [],
        "final_answer": "",
        "model": "",
        "streaming": streaming,
        "generation_messages": [],
    }


def _sse(payload: dict | str) -> str:
    data = payload if isinstance(payload, str) else json.dumps(payload, ensure_ascii=False)
    return f"data: {data}\n\n"


@router.post("/chat", response_model=AgentChatResponse)
def agent_chat(request: AgentChatRequest) -> AgentChatResponse:
    """以一次同步图调用完成路由、可选检索和回答生成。"""

    initial_state = _state(request, streaming=False)
    final_state = get_compiled_graph().invoke(initial_state)
    references = final_state.get("context", [])
    return AgentChatResponse(
        answer=final_state["final_answer"],
        model=final_state["model"],
        source="rag" if references else "llm",
        references=[Reference(**item) for item in references],
        timestamp=datetime.now(timezone.utc),
    )


@router.post("/chat/stream")
def agent_chat_stream(request: AgentChatRequest) -> StreamingResponse:
    """让完整可信历史经过compiled LangGraph路由后进行token流式生成。"""

    def event_generator():
        try:
            final_state = get_compiled_graph().invoke(_state(request, streaming=True))
            references = final_state.get("context", [])
            yield _sse({
                "type": "metadata",
                "model": final_state["model"],
                "source": "rag" if references else "llm",
                "references": references,
            })

            has_content = False
            llm = LLMClient()
            for token in llm.chat_stream(final_state["generation_messages"]):
                if token:
                    has_content = True
                    yield _sse({"type": "token", "token": token})
            if not has_content:
                raise ValueError("stream returned no content")
            yield _sse("[DONE]")
        except Exception:
            logger.exception("Agent SSE流式生成失败")
            yield _sse({
                "type": "error",
                "code": "AI_STREAM_ERROR",
                "message": "AI流式请求失败",
            })

    return StreamingResponse(event_generator(), media_type="text/event-stream")
