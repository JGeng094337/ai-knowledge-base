"""
FastAPI 全局异常处理模块。

学习重点：
- Spring Boot 里常用 @RestControllerAdvice 做统一异常处理。
- FastAPI 里可以用 app.exception_handler(...) 注册异常处理函数。
- 统一错误格式能让前端和 Java 后端更容易判断错误原因。
"""

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse

from app.exceptions import (
    AIServiceException,
    ConfigurationException,
    DocumentProcessException,
    EmbeddingAPIException,
    LLMAPIException,
)


def register_exception_handlers(app: FastAPI) -> None:
    """注册全局异常处理器。"""

    @app.exception_handler(ConfigurationException)
    async def handle_config_error(request: Request, exc: ConfigurationException) -> JSONResponse:
        return JSONResponse(status_code=500, content=_error("CONFIG_ERROR", str(exc)))

    @app.exception_handler(LLMAPIException)
    async def handle_llm_error(request: Request, exc: LLMAPIException) -> JSONResponse:
        return JSONResponse(status_code=502, content=_error("LLM_API_ERROR", str(exc)))

    @app.exception_handler(EmbeddingAPIException)
    async def handle_embedding_error(request: Request, exc: EmbeddingAPIException) -> JSONResponse:
        return JSONResponse(status_code=502, content=_error("EMBEDDING_API_ERROR", str(exc)))

    @app.exception_handler(DocumentProcessException)
    async def handle_document_error(request: Request, exc: DocumentProcessException) -> JSONResponse:
        return JSONResponse(status_code=400, content=_error("DOCUMENT_PROCESS_ERROR", str(exc)))

    @app.exception_handler(AIServiceException)
    async def handle_ai_service_error(request: Request, exc: AIServiceException) -> JSONResponse:
        return JSONResponse(status_code=500, content=_error("AI_SERVICE_ERROR", str(exc)))

    @app.exception_handler(Exception)
    async def handle_unexpected_error(request: Request, exc: Exception) -> JSONResponse:
        # 未预期异常只返回通用信息，避免把内部堆栈暴露给前端或 Java 后端。
        return JSONResponse(status_code=500, content=_error("INTERNAL_ERROR", "服务内部错误，请查看服务端日志"))


def _error(code: str, message: str) -> dict:
    """构造统一错误响应。"""

    return {"error": True, "code": code, "message": message, "detail": message}
