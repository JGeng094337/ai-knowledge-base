"""
AI 服务入口文件。

这个文件属于 FastAPI 层，主要负责三件事：
1. 定义接口请求体和响应体。
2. 注册 HTTP 路由，例如 /health、/chat、/chat/rag、/documents/process。
3. 把请求转交给 LLM 或 RAG 模块处理。

学习重点：
- FastAPI 的 Controller 写法和 Spring Boot Controller 很像。
- Pydantic BaseModel 类似 Java DTO，用来描述 JSON 数据结构。
- 真正复杂的逻辑不要堆在 main.py，而是拆到 llm/、rag/ 等模块。
"""

import json
import logging
from datetime import datetime, timezone
from typing import Literal

from fastapi import FastAPI, Path, Query
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field

from app.exceptions import AIServiceException, DocumentProcessException
from app.agent.graph import prepare_stream_context
from app.agent.router import router as agent_router
from app.llm.client import LLMClient
from app.middleware import register_exception_handlers
from app.rag.embedder import embed_texts
from app.rag.loader import load_document
from app.rag.prompt import build_rag_messages
from app.rag.retriever import retrieve
from app.rag.splitter import split_text
from app.rag.store import collection_exists, delete_document_chunks, store_document_chunks


logger = logging.getLogger(__name__)

# KNOWLEDGE_POINT: FastAPI 应用对象 - uvicorn 启动时会加载这个 app。
app = FastAPI(title="AI Knowledge Base Service", version="0.2.0")
register_exception_handlers(app)
app.include_router(agent_router, prefix="/agent", tags=["agent"])


class HealthResponse(BaseModel):
    """健康检查接口的响应 DTO。"""

    status: str = "ok"
    service: str = "ai-service"
    timestamp: datetime


class ChatRequest(BaseModel):
    """
    普通聊天接口请求 DTO。

    kb_id 是可选字段：
    - 不传 kb_id：直接调用 LLM。
    - 传 kb_id：可以让 /chat 走 RAG 链路，当前为了更清晰也单独提供 /chat/rag。
    """

    message: str = Field(..., min_length=1, max_length=4000)
    kb_id: int | None = Field(default=None, description="知识库 ID；为空时走普通 LLM 对话")


class Reference(BaseModel):
    """RAG 引用来源 DTO。"""

    content: str
    score: float
    metadata: dict = Field(default_factory=dict)


class ChatResponse(BaseModel):
    """聊天接口响应 DTO。"""

    answer: str
    model: str
    source: Literal["llm", "rag"]
    references: list[Reference] = Field(default_factory=list)
    timestamp: datetime


class ProcessDocumentRequest(BaseModel):
    """文档处理接口请求 DTO。"""

    file_path: str = Field(..., min_length=1, description="Java 后端保存后的文档路径")
    kb_id: int = Field(..., ge=1, description="知识库 ID，用于隔离向量库 Collection")
    document_id: int = Field(..., ge=1, description="MySQL 中可信的文档 ID")
    original_name: str = Field(..., min_length=1, max_length=255, description="文档原始名称")


class ProcessDocumentResponse(BaseModel):
    """文档处理接口响应 DTO。"""

    document_id: int = Field(..., ge=1)
    kb_id: int = Field(..., ge=1)
    chunk_count: int = Field(..., ge=1)
    status: Literal["completed"]


class DeleteDocumentVectorsResponse(BaseModel):
    """按文档删除向量的响应 DTO。"""

    document_id: int = Field(..., ge=1)
    kb_id: int = Field(..., ge=1)
    deleted_count: int = Field(..., ge=0)
    status: Literal["deleted"]


def process_document_pipeline(
    file_path: str,
    kb_id: int,
    document_id: int,
    original_name: str,
) -> ProcessDocumentResponse:
    """
    串联“文档加载 -> 文本切分 -> 向量化 -> 入库”的完整流程。

    参数：
    - file_path：本地文档路径，支持 .txt、.md、.pdf。
    - kb_id：知识库 ID，不同知识库使用不同 Chroma Collection。
    - document_id：MySQL 中的文档 ID，用于隔离同一知识库内的不同文档。
    - original_name：对外可展示的原始文件名，不把服务器绝对路径写入向量元数据。

    返回：
    - ProcessDocumentResponse：包含处理的 chunk 数量和状态。

    KNOWLEDGE_POINT: RAG 入库链路 - 文档只有先被切分并向量化，后续才能被检索。
    """

    try:
        text = load_document(file_path)
        chunks = split_text(text)
        embeddings = embed_texts(chunks)
        metadatas = [
            {
                "kb_id": kb_id,
                "document_id": document_id,
                "document_name": original_name,
                "chunk_index": index,
            }
            for index, _ in enumerate(chunks)
        ]
        store_document_chunks(
            kb_id=kb_id,
            document_id=document_id,
            chunks=chunks,
            embeddings=embeddings,
            metadatas=metadatas,
        )
        return ProcessDocumentResponse(
            document_id=document_id,
            kb_id=kb_id,
            chunk_count=len(chunks),
            status="completed",
        )
    except AIServiceException:
        raise
    except Exception as exc:
        raise DocumentProcessException("文档处理失败") from exc


def _sse_data(payload: dict | str) -> str:
    """
    把普通数据包装成 SSE 协议格式。

    SSE 每一帧的格式是：
    data: xxx\n\n

    KNOWLEDGE_POINT: SSE - 服务端可以不断向客户端推送文本事件，适合流式大模型输出。
    """

    if isinstance(payload, str):
        return f"data: {payload}\n\n"
    return f"data: {json.dumps(payload, ensure_ascii=False)}\n\n"


@app.get("/health", response_model=HealthResponse)
def health() -> HealthResponse:
    """
    健康检查接口。

    用途：
    - 直接访问 Python 服务，确认 FastAPI 是否启动。
    - Java 后端通过 /api/ai/health 间接调用它，确认 Java -> Python 链路是否连通。
    """

    return HealthResponse(timestamp=datetime.now(timezone.utc))


@app.post("/chat", response_model=ChatResponse)
def chat(request: ChatRequest) -> ChatResponse:
    """
    普通聊天接口。

    不传 kb_id 时直接调用 LLM；传 kb_id 时转交给 RAG 接口逻辑。
    """

    if request.kb_id is not None:
        return chat_rag(request)

    llm = LLMClient()
    answer = llm.chat([
        {"role": "system", "content": "你是一个简洁、准确的 AI 助手。"},
        {"role": "user", "content": request.message.strip()},
    ])
    return ChatResponse(
        answer=answer,
        model=llm.model_name,
        source="llm",
        references=[],
        timestamp=datetime.now(timezone.utc),
    )


@app.post("/chat/rag", response_model=ChatResponse)
def chat_rag(request: ChatRequest) -> ChatResponse:
    """
    RAG 问答接口。

    流程：
    1. 根据 kb_id 找到对应向量库 Collection。
    2. 把用户问题向量化并检索 top_k 相关片段。
    3. 把检索片段拼进 Prompt。
    4. 调用 LLM 生成最终回答。
    """

    if request.kb_id is None:
        raise DocumentProcessException("RAG 问答必须传入 kb_id")
    if not collection_exists(request.kb_id):
        raise DocumentProcessException(f"知识库 kb_id={request.kb_id} 尚未处理文档或向量库不存在")

    references = retrieve(query=request.message, kb_id=request.kb_id, top_k=5)
    if not references:
        return ChatResponse(
            answer="该知识库中没有与问题相关的文档",
            model="none",
            source="rag",
            references=[],
            timestamp=datetime.now(timezone.utc),
        )

    llm = LLMClient()
    messages = build_rag_messages(question=request.message, references=references)
    answer = llm.chat(messages)
    return ChatResponse(
        answer=answer,
        model=llm.model_name,
        source="rag",
        references=[Reference(**item) for item in references],
        timestamp=datetime.now(timezone.utc),
    )


@app.post("/documents/process", response_model=ProcessDocumentResponse)
def process_document(request: ProcessDocumentRequest) -> ProcessDocumentResponse:
    """
    文档处理接口。

    Java 后端完成资源归属校验后，把数据库中的可信文档标识、知识库标识、
    保存路径和原始文件名传给该接口。Python负责解析、切分、生成Embedding，
    并按document_id幂等写入ChromaDB。
    """

    return process_document_pipeline(
        file_path=request.file_path,
        kb_id=request.kb_id,
        document_id=request.document_id,
        original_name=request.original_name,
    )


@app.delete(
    "/documents/{document_id}/vectors",
    response_model=DeleteDocumentVectorsResponse,
)
def delete_document_vectors(
    document_id: int = Path(..., ge=1),
    kb_id: int = Query(..., ge=1),
) -> DeleteDocumentVectorsResponse:
    deleted_count = delete_document_chunks(kb_id=kb_id, document_id=document_id)
    return DeleteDocumentVectorsResponse(
        document_id=document_id,
        kb_id=kb_id,
        deleted_count=deleted_count,
        status="deleted",
    )


@app.post("/chat/stream")
def chat_stream(request: ChatRequest) -> StreamingResponse:
    """
    SSE 流式聊天接口。

    请求体与 /chat 一致：
    {
        "message": "用户问题",
        "kb_id": 1
    }

    行为：
    - kb_id 为空：直接调用 LLM 的流式输出。
    - kb_id 有值：先走 Agent 路由和检索，再把引用来源作为第一帧发给客户端。
    """

    def event_generator():
        try:
            references, messages = prepare_stream_context(message=request.message, kb_id=request.kb_id)
            if references:
                yield _sse_data({"references": references})

            llm = LLMClient()
            for token in llm.chat_stream(messages):
                yield _sse_data({"token": token})
            yield _sse_data("[DONE]")
        except Exception as exc:
            logger.exception("SSE流式生成失败")
            yield _sse_data({
                "error": True,
                "code": "AI_STREAM_ERROR",
                "message": "AI流式请求失败",
            })

    return StreamingResponse(event_generator(), media_type="text/event-stream")
