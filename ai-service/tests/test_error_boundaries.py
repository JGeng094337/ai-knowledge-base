import pytest

from app import main
from app.exceptions import ConfigurationException, DocumentProcessException
from app.rag import store


def test_vector_client_does_not_reclassify_configuration_error(monkeypatch):
    configuration_error = ConfigurationException("missing config")

    def fail_settings():
        raise configuration_error

    monkeypatch.setattr(store, "get_settings", fail_settings)

    with pytest.raises(ConfigurationException) as captured:
        store._client()

    assert captured.value is configuration_error


def test_pipeline_hides_unexpected_internal_message(monkeypatch):
    internal_error = RuntimeError("D:/secret/internal/path")

    def fail_loader(file_path):
        raise internal_error

    monkeypatch.setattr(main, "load_document", fail_loader)

    with pytest.raises(DocumentProcessException) as captured:
        main.process_document_pipeline("ignored.txt", 4, 12, "ignored.txt")

    assert str(captured.value) == "文档处理失败"
    assert captured.value.__cause__ is internal_error
