"""
FastAPI 全局异常处理模块。

学习重点：
- Spring Boot 里常用 @RestControllerAdvice 做统一异常处理。
- FastAPI 里可以用 app.exception_handler(...) 注册异常处理函数。
- 统一错误格式能让前端和 Java 后端更容易判断错误原因。
"""

import logging

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse

from app.exceptions import (
    AIServiceException,
    ConfigurationException,
    DocumentInputException,
    EmbeddingException,
    LLMAPIException,
    VectorStoreException,
)

logger = logging.getLogger(__name__)


def register_exception_handlers(app: FastAPI) -> None:
    """注册全局异常处理器。"""

    @app.exception_handler(ConfigurationException)
    async def handle_config_error(request: Request, exc: ConfigurationException) -> JSONResponse:
        logger.exception("AI service configuration error")
        return JSONResponse(status_code=500, content=_error("CONFIG_ERROR", str(exc)))

    @app.exception_handler(LLMAPIException)
    async def handle_llm_error(request: Request, exc: LLMAPIException) -> JSONResponse:
        logger.exception("LLM API request failed")
        return JSONResponse(status_code=502, content=_error("LLM_API_ERROR", str(exc)))

    @app.exception_handler(EmbeddingException)
    async def handle_embedding_error(request: Request, exc: EmbeddingException) -> JSONResponse:
        logger.exception("Embedding operation failed")
        return JSONResponse(status_code=500, content=_error("EMBEDDING_ERROR", str(exc)))

    @app.exception_handler(DocumentInputException)
    async def handle_document_error(request: Request, exc: DocumentInputException) -> JSONResponse:
        logger.warning("Document request rejected: %s", exc)
        return JSONResponse(status_code=400, content=_error("DOCUMENT_INPUT_ERROR", str(exc)))

    @app.exception_handler(VectorStoreException)
    async def handle_vector_store_error(request: Request, exc: VectorStoreException) -> JSONResponse:
        logger.exception("Vector store operation failed")
        return JSONResponse(status_code=503, content=_error("VECTOR_STORE_ERROR", str(exc)))

    @app.exception_handler(AIServiceException)
    async def handle_ai_service_error(request: Request, exc: AIServiceException) -> JSONResponse:
        logger.exception("AI service operation failed")
        return JSONResponse(status_code=500, content=_error("AI_SERVICE_ERROR", str(exc)))

    @app.exception_handler(Exception)
    async def handle_unexpected_error(request: Request, exc: Exception) -> JSONResponse:
        logger.exception("Unhandled AI service error")
        return JSONResponse(status_code=500, content=_error("INTERNAL_ERROR", "服务内部错误，请查看服务端日志"))


def _error(code: str, message: str) -> dict:
    """构造统一错误响应。"""

    return {"error": True, "code": code, "message": message, "detail": message}
