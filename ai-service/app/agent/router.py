"""把编译后的 LangGraph 暴露为内部 HTTP API。"""

from datetime import datetime, timezone

from fastapi import APIRouter

from app.agent.graph import AgentState, get_compiled_graph
from app.agent.schemas import AgentChatRequest, AgentChatResponse, Reference


router = APIRouter()


@router.post("/chat", response_model=AgentChatResponse)
def agent_chat(request: AgentChatRequest) -> AgentChatResponse:
    """以一次同步图调用完成路由、可选检索和回答生成。"""

    initial_state: AgentState = {
        "messages": [item.model_dump() for item in request.messages],
        "kb_id": request.kb_id,
        "context": [],
        "final_answer": "",
        "model": "",
    }
    final_state = get_compiled_graph().invoke(initial_state)
    references = final_state.get("context", [])
    return AgentChatResponse(
        answer=final_state["final_answer"],
        model=final_state["model"],
        source="rag" if references else "llm",
        references=[Reference(**item) for item in references],
        timestamp=datetime.now(timezone.utc),
    )
