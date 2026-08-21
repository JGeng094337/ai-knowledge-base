import chromadb
import pytest

from app.exceptions import DocumentInputException, VectorStoreException
from app.rag import store


def _chunks(count: int, prefix: str) -> tuple[list[str], list[list[float]], list[dict]]:
    chunks = [f"{prefix}-{index}" for index in range(count)]
    embeddings = [[float(index), float(index + 1)] for index in range(count)]
    metadatas = [{"document_name": f"{prefix}.txt"} for _ in range(count)]
    return chunks, embeddings, metadatas


def test_document_chunks_are_isolated_idempotent_and_remove_stale_tail(tmp_path, monkeypatch):
    client = chromadb.PersistentClient(path=str(tmp_path / "chroma"))
    monkeypatch.setattr(store, "_client", lambda: client)

    store.store_document_chunks(4, 12, *_chunks(5, "doc12"))
    store.store_document_chunks(4, 13, *_chunks(2, "doc13"))
    store.store_document_chunks(4, 12, *_chunks(5, "doc12-retry"))
    store.store_document_chunks(4, 12, *_chunks(3, "doc12-short"))

    collection = client.get_collection("kb_4")
    result = collection.get(include=["documents", "metadatas"])

    assert set(result["ids"]) == {
        "doc_12_chunk_0",
        "doc_12_chunk_1",
        "doc_12_chunk_2",
        "doc_13_chunk_0",
        "doc_13_chunk_1",
    }
    assert collection.count() == 5

    by_id = {
        item_id: (document, metadata)
        for item_id, document, metadata in zip(
            result["ids"], result["documents"], result["metadatas"]
        )
    }
    assert by_id["doc_12_chunk_0"][0] == "doc12-short-0"
    assert by_id["doc_13_chunk_0"][0] == "doc13-0"
    assert by_id["doc_12_chunk_0"][1]["document_id"] == 12
    assert by_id["doc_12_chunk_0"][1]["kb_id"] == 4
    assert "source" not in by_id["doc_12_chunk_0"][1]
    assert "file_path" not in by_id["doc_12_chunk_0"][1]


def test_store_document_chunks_rejects_mismatched_lengths():
    with pytest.raises(DocumentInputException):
        store.store_document_chunks(
            kb_id=4,
            document_id=12,
            chunks=["a"],
            embeddings=[[1.0, 2.0]],
            metadatas=[],
        )


def test_delete_document_chunks_keeps_other_documents(tmp_path, monkeypatch):
    client = chromadb.PersistentClient(path=str(tmp_path / "chroma"))
    monkeypatch.setattr(store, "_client", lambda: client)
    store.store_document_chunks(4, 12, *_chunks(2, "doc12"))
    store.store_document_chunks(4, 13, *_chunks(2, "doc13"))

    first_deleted_count = store.delete_document_chunks(4, 12)
    second_deleted_count = store.delete_document_chunks(4, 12)

    collection = client.get_collection("kb_4")
    assert first_deleted_count == 2
    assert second_deleted_count == 0
    assert set(collection.get()["ids"]) == {"doc_13_chunk_0", "doc_13_chunk_1"}


def test_collection_exists_only_turns_not_found_into_false(tmp_path, monkeypatch):
    client = chromadb.PersistentClient(path=str(tmp_path / "chroma"))
    monkeypatch.setattr(store, "_client", lambda: client)
    assert store.collection_exists(999) is False

    class UnavailableClient:
        def get_collection(self, name):
            raise PermissionError("denied")

    monkeypatch.setattr(store, "_client", lambda: UnavailableClient())
    with pytest.raises(VectorStoreException) as captured:
        store.collection_exists(4)

    assert "暂时不可用" in str(captured.value)
    assert isinstance(captured.value.__cause__, PermissionError)
