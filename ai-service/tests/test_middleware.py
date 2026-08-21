import logging

from fastapi import FastAPI
from fastapi.testclient import TestClient

from app.exceptions import (
    DocumentInputException,
    EmbeddingException,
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

    with caplog.at_level(logging.ERROR, logger="app.middleware"):
        client.get("/vector")

    record = next(
        item for item in caplog.records
        if item.getMessage() == "Vector store operation failed"
    )
    assert isinstance(record.exc_info[1], VectorStoreException)
