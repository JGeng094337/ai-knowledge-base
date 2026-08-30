import logging

from fastapi import FastAPI
from fastapi.testclient import TestClient

from app.exceptions import (
    DocumentInputException,
    EmbeddingException,
    LLMAPIException,
    VectorStoreException,
)
from app.middleware import register_exception_handlers


def _test_app() -> FastAPI:
    app = FastAPI()
    register_exception_handlers(app)

    @app.get("/document")
    def document_error():
        raise DocumentInputException("invalid document")

    @app.get("/embedding")
    def embedding_error():
        raise EmbeddingException("embedding failed")

    @app.get("/vector")
    def vector_error():
        raise VectorStoreException("vector failed")

    @app.get("/llm")
    def llm_error():
        raise LLMAPIException("sdk leaked secret-stage3 and https://internal.invalid")

    @app.get("/unexpected")
    def unexpected_error():
        raise RuntimeError("secret detail")

    return app


def test_exception_categories_have_distinct_http_statuses():
    client = TestClient(_test_app(), raise_server_exceptions=False)

    assert client.get("/document").status_code == 400
    assert client.get("/embedding").status_code == 500
    assert client.get("/vector").status_code == 503
    response = client.get("/unexpected")
    assert response.status_code == 500
    assert "secret detail" not in response.text


def test_server_error_log_retains_original_exception(caplog):
    client = TestClient(_test_app(), raise_server_exceptions=False)
    app_logger = logging.getLogger("app")
    app_logger.addHandler(caplog.handler)

    try:
        with caplog.at_level(logging.ERROR, logger="app.middleware"):
            client.get("/vector")
    finally:
        app_logger.removeHandler(caplog.handler)

    record = next(
        item for item in caplog.records
        if item.getMessage() == "向量存储操作失败"
    )
    assert isinstance(record.exc_info[1], VectorStoreException)


def test_llm_server_error_uses_fixed_public_message():
    client = TestClient(_test_app(), raise_server_exceptions=False)

    response = client.get("/llm")

    assert response.status_code == 502
    assert response.json()["code"] == "LLM_API_ERROR"
    assert response.json()["message"] == "大模型服务暂时不可用"
    assert "secret-stage3" not in response.text
    assert "internal.invalid" not in response.text
