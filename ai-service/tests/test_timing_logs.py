import logging
import sys
from types import SimpleNamespace

import pytest

from app.exceptions import LLMAPIException
from app.llm.client import LLMClient
from app.rag import embedder, retriever


class FakeEmbedding:
    def tolist(self):
        return [0.1, 0.2]


def messages(caplog) -> str:
    return " ".join(record.getMessage() for record in caplog.records)


@pytest.fixture(autouse=True)
def capture_application_logs(caplog):
    app_logger = logging.getLogger("app")
    app_logger.addHandler(caplog.handler)
    try:
        yield
    finally:
        app_logger.removeHandler(caplog.handler)


def test_embedding_timing_log_does_not_include_input(monkeypatch, caplog):
    class FakeModel:
        def encode(self, texts, show_progress_bar):
            return [FakeEmbedding() for _ in texts]

    monkeypatch.setattr(embedder, "_get_model", lambda: FakeModel())

    with caplog.at_level(logging.INFO, logger="app.rag.embedder"):
        assert embedder.embed_texts(["secret-stage3-input"]) == [[0.1, 0.2]]

    text = messages(caplog)
    assert "阶段=model_encode" in text
    assert "耗时毫秒=" in text
    assert "secret-stage3-input" not in text


def test_model_loader_uses_canonical_repository_name(monkeypatch):
    captured = {}

    def fake_constructor(model_name, **kwargs):
        captured["model_name"] = model_name
        captured["kwargs"] = kwargs
        return object()

    monkeypatch.setitem(
        sys.modules,
        "sentence_transformers",
        SimpleNamespace(SentenceTransformer=fake_constructor),
    )
    monkeypatch.setattr(embedder, "_model", None)

    embedder._get_model()

    assert captured["model_name"] == "sentence-transformers/all-MiniLM-L6-v2"
    assert captured["kwargs"] == {"local_files_only": True}


def test_model_loader_falls_back_to_download_when_cache_is_missing(monkeypatch):
    calls = []
    downloaded_model = object()

    def fake_constructor(model_name, **kwargs):
        calls.append((model_name, kwargs))
        if kwargs.get("local_files_only"):
            raise OSError("model is not cached")
        return downloaded_model

    monkeypatch.setitem(
        sys.modules,
        "sentence_transformers",
        SimpleNamespace(SentenceTransformer=fake_constructor),
    )
    monkeypatch.setattr(embedder, "_model", None)

    assert embedder._get_model() is downloaded_model
    assert calls == [
        ("sentence-transformers/all-MiniLM-L6-v2", {"local_files_only": True}),
        ("sentence-transformers/all-MiniLM-L6-v2", {}),
    ]


def test_retrieval_logs_embedding_and_chroma_without_query(monkeypatch, caplog):
    class FakeCollection:
        def query(self, query_embeddings, n_results):
            return {"documents": [[]], "distances": [[]], "metadatas": [[]]}

    fake_client = SimpleNamespace(get_collection=lambda name: FakeCollection())
    monkeypatch.setattr(retriever, "embed_texts", lambda texts: [[0.1, 0.2]])
    monkeypatch.setattr(retriever, "_client", lambda: fake_client)

    with caplog.at_level(logging.INFO, logger="app.rag.retriever"):
        assert retriever.retrieve("secret-query", kb_id=5) == []

    text = messages(caplog)
    assert "阶段=query_embedding" in text
    assert "阶段=chroma_query" in text
    assert "secret-query" not in text


def test_non_stream_llm_logs_total_without_prompt(monkeypatch, caplog):
    response = SimpleNamespace(
        choices=[SimpleNamespace(message=SimpleNamespace(content="secret-answer"))]
    )
    completions = SimpleNamespace(create=lambda **kwargs: response)
    fake_client = SimpleNamespace(chat=SimpleNamespace(completions=completions))
    client = object.__new__(LLMClient)
    client.model_name = "fake-model"
    monkeypatch.setattr(LLMClient, "_client", lambda self: fake_client)

    with caplog.at_level(logging.INFO, logger="app.llm.client"):
        assert client.chat([{"role": "user", "content": "secret-prompt"}]) == "secret-answer"

    text = messages(caplog)
    assert "阶段=llm_non_stream_total" in text
    assert "secret-prompt" not in text
    assert "secret-answer" not in text


def test_non_stream_llm_rejects_empty_content(monkeypatch):
    response = SimpleNamespace(
        choices=[SimpleNamespace(message=SimpleNamespace(content="   "))]
    )
    completions = SimpleNamespace(create=lambda **kwargs: response)
    fake_client = SimpleNamespace(chat=SimpleNamespace(completions=completions))
    client = object.__new__(LLMClient)
    client.model_name = "fake-model"
    monkeypatch.setattr(LLMClient, "_client", lambda self: fake_client)

    with pytest.raises(LLMAPIException, match="大模型返回空内容"):
        client.chat([{"role": "user", "content": "question"}])


def test_stream_llm_logs_first_event_and_total_without_content(monkeypatch, caplog):
    events = [SimpleNamespace(choices=[SimpleNamespace(delta=SimpleNamespace(content="secret-token"))])]
    completions = SimpleNamespace(create=lambda **kwargs: iter(events))
    fake_client = SimpleNamespace(chat=SimpleNamespace(completions=completions))
    client = object.__new__(LLMClient)
    client.model_name = "fake-model"
    monkeypatch.setattr(LLMClient, "_client", lambda self: fake_client)

    with caplog.at_level(logging.INFO, logger="app.llm.client"):
        assert list(client.chat_stream([{"role": "user", "content": "secret-prompt"}])) == ["secret-token"]

    text = messages(caplog)
    assert "阶段=llm_stream_first_event" in text
    assert "阶段=llm_stream_total" in text
    assert "secret-prompt" not in text
    assert "secret-token" not in text
