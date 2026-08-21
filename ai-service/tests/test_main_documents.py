from fastapi.testclient import TestClient

from app import main


client = TestClient(main.app, raise_server_exceptions=False)


def test_process_document_requires_document_id():
    response = client.post(
        "/documents/process",
        json={
            "kb_id": 4,
            "file_path": "D:/trusted/document.txt",
            "original_name": "document.txt",
        },
    )

    assert response.status_code == 422


def test_process_document_rejects_blank_original_name():
    response = client.post(
        "/documents/process",
        json={
            "document_id": 12,
            "kb_id": 4,
            "file_path": "D:/trusted/document.txt",
            "original_name": "",
        },
    )

    assert response.status_code == 422


def test_process_document_returns_trusted_contract(monkeypatch):
    captured = {}

    def fake_pipeline(file_path, kb_id, document_id, original_name):
        captured.update(
            file_path=file_path,
            kb_id=kb_id,
            document_id=document_id,
            original_name=original_name,
        )
        return main.ProcessDocumentResponse(
            document_id=document_id,
            kb_id=kb_id,
            chunk_count=3,
            status="completed",
        )

    monkeypatch.setattr(main, "process_document_pipeline", fake_pipeline)
    response = client.post(
        "/documents/process",
        json={
            "document_id": 12,
            "kb_id": 4,
            "file_path": "D:/trusted/document.txt",
            "original_name": "document.txt",
        },
    )

    assert response.status_code == 200
    assert response.json() == {
        "document_id": 12,
        "kb_id": 4,
        "chunk_count": 3,
        "status": "completed",
    }
    assert captured == {
        "file_path": "D:/trusted/document.txt",
        "kb_id": 4,
        "document_id": 12,
        "original_name": "document.txt",
    }
