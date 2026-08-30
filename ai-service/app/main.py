"""
AI 服务入口文件。

这个文件属于 FastAPI 层，主要负责三件事：
1. 定义接口请求体和响应体。
2. 注册 HTTP 路由，例如 /health、/agent/chat、/documents/process。
3. 把聊天交给Agent路由，把文档请求交给RAG入库模块。

学习重点：
- FastAPI 的 Controller 写法和 Spring Boot Controller 很像。
- Pydantic BaseModel 类似 Java DTO，用来描述 JSON 数据结构。
- 真正复杂的逻辑不要堆在 main.py，而是拆到 llm/、rag/ 等模块。
"""

from datetime import datetime, timezone
from typing import Literal

from fastapi import FastAPI, Path, Query
from pydantic import BaseModel, Field

from app.exceptions import AIServiceException, DocumentProcessException
from app.agent.router import router as agent_router
from app.logging_config import configure_application_logging
from app.middleware import register_exception_handlers
from app.rag.embedder import embed_texts
from app.rag.loader import load_document
from app.rag.splitter import split_text
from app.rag.store import delete_document_chunks, store_document_chunks


# KNOWLEDGE_POINT: FastAPI 应用对象 - uvicorn 启动时会加载这个 app。
configure_application_logging()
app = FastAPI(title="AI Knowledge Base Service", version="0.2.0")
register_exception_handlers(app)
app.include_router(agent_router, prefix="/agent", tags=["agent"])


class HealthResponse(BaseModel):
    """健康检查接口的响应 DTO。"""

    status: str = "ok"
    service: str = "ai-service"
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


@app.get("/health", response_model=HealthResponse)
def health() -> HealthResponse:
    """
    健康检查接口。

    用途：
    - 直接访问 Python 服务，确认 FastAPI 是否启动。
    - Java 后端通过 /api/ai/health 间接调用它，确认 Java -> Python 链路是否连通。
    """

    return HealthResponse(timestamp=datetime.now(timezone.utc))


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
