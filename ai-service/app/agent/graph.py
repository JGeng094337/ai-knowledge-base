"""
LangGraph Agent 编排模块。

这个文件负责把“是否检索、如何检索、如何生成回答”组织成一张图。

KNOWLEDGE_POINT: LangGraph StateGraph - 用节点和边描述 Agent 的执行流程。
"""

from typing import Literal, TypedDict

from app.exceptions import DocumentProcessException
from app.llm.client import LLMClient
from app.rag.prompt import build_rag_messages
from app.rag.retriever import retrieve


class AgentState(TypedDict):
    """Agent 在图中流转的状态。"""

    messages: list[dict[str, str]]
    kb_id: int | None
    context: list[dict]
    final_answer: str
    model: str


SIMPLE_GREETING_KEYWORDS = {"你好", "您好", "hello", "hi", "嗨", "早上好", "晚上好"}


def _last_user_message(state: AgentState) -> str:
    """取最后一条用户消息。"""

    for message in reversed(state["messages"]):
        if message.get("role") == "user":
            return message.get("content", "")
    return ""


def _is_simple_greeting(text: str) -> bool:
    """判断是否是简单寒暄。"""

    normalized = text.strip().lower()
    return normalized in SIMPLE_GREETING_KEYWORDS


def should_use_rag(state: AgentState) -> bool:
    """
    判断是否需要走 RAG。

    条件：
    - kb_id 非空，说明用户指定了知识库。
    - 用户输入不是简单寒暄，避免“你好”这种问题也去检索知识库。
    """

    return state.get("kb_id") is not None and not _is_simple_greeting(_last_user_message(state))


def router_node(state: AgentState) -> AgentState:
    """
    路由节点。

    这里不修改状态，只负责让条件边根据 should_use_rag 决定下一步：
    - 需要知识库：router -> retrieve -> generate
    - 不需要知识库：router -> generate
    """

    return state


def retrieve_node(state: AgentState) -> AgentState:
    """
    检索节点。

    调用 rag.retriever.retrieve()，把检索到的参考资料写入 context。
    """

    kb_id = state.get("kb_id")
    if kb_id is None:
        return {**state, "context": []}
    context = retrieve(query=_last_user_message(state), kb_id=kb_id, top_k=5)
    return {**state, "context": context}


def generate_node(state: AgentState) -> AgentState:
    """
    生成节点。

    如果 context 不为空，就构造 RAG Prompt；否则直接使用原始 messages 调 LLM。
    """

    llm = LLMClient()
    if state.get("context"):
        rag_messages = build_rag_messages(
            question=_last_user_message(state),
            references=state["context"],
        )
        messages = [rag_messages[0], *state["messages"][:-1], rag_messages[-1]]
    else:
        messages = [
            {"role": "system", "content": "你是一个简洁、准确的 AI 助手。"},
            *state["messages"],
        ]
    final_answer = llm.chat(messages)
    return {**state, "final_answer": final_answer, "model": llm.model_name}


def _route_after_router(state: AgentState) -> Literal["retrieve", "generate"]:
    """条件边：决定 router 后面走 retrieve 还是 generate。"""

    return "retrieve" if should_use_rag(state) else "generate"


def _build_graph():
    """构建并编译 LangGraph。"""

    try:
        from langgraph.graph import END, StateGraph
    except ImportError as exc:
        raise DocumentProcessException("缺少 langgraph 依赖，请先执行 pip install -r requirements.txt") from exc

    graph = StateGraph(AgentState)
    graph.add_node("router", router_node)
    graph.add_node("retrieve", retrieve_node)
    graph.add_node("generate", generate_node)
    graph.set_entry_point("router")
    graph.add_conditional_edges("router", _route_after_router, {"retrieve": "retrieve", "generate": "generate"})
    graph.add_edge("retrieve", "generate")
    graph.add_edge("generate", END)
    return graph.compile()


try:
    compiled_graph = _build_graph()
except DocumentProcessException:
    # 允许未安装 langgraph 时 FastAPI 仍能启动 /health。
    # 真正调用 Agent/SSE 时会通过 get_compiled_graph() 抛出清晰错误。
    compiled_graph = None


def get_compiled_graph():
    """获取已编译的 LangGraph；未安装依赖时抛出清晰异常。"""

    if compiled_graph is None:
        return _build_graph()
    return compiled_graph


def prepare_stream_context(message: str, kb_id: int | None) -> tuple[list[dict], list[dict[str, str]]]:
    """
    为 SSE 流式输出准备引用资料和 LLM messages。

    这里复用 Agent 的路由判断：
    - 需要 RAG：先 retrieve，再用 RAG Prompt 生成 messages。
    - 不需要 RAG：直接返回普通 LLM messages。
    """

    state: AgentState = {
        "messages": [
            {"role": "system", "content": "你是一个简洁、准确的 AI 助手。"},
            {"role": "user", "content": message.strip()},
        ],
        "kb_id": kb_id,
        "context": [],
        "final_answer": "",
        "model": "",
    }
    if should_use_rag(state):
        state = retrieve_node(state)
        return state["context"], build_rag_messages(question=message, references=state["context"])
    return [], state["messages"]

