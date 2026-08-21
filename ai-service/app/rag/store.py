"""
向量存储模块。

使用 ChromaDB PersistentClient，把向量数据持久化到 ./chroma_data。
"""

from app.config import get_settings
from app.exceptions import DocumentInputException, VectorStoreException
from chromadb.errors import NotFoundError


def _collection_name(kb_id: int) -> str:
    """按知识库 ID 生成 Collection 名称。"""

    return f"kb_{kb_id}"


def _client():
    """懒加载 ChromaDB 客户端。"""

    try:
        import chromadb
    except ImportError as exc:
        raise VectorStoreException("向量存储服务依赖缺失") from exc
    settings = get_settings()
    try:
        return chromadb.PersistentClient(path=settings.chroma_persist_dir)
    except Exception as exc:
        raise VectorStoreException("向量存储服务暂时不可用") from exc


def store_document_chunks(
    kb_id: int,
    document_id: int,
    chunks: list[str],
    embeddings: list[list[float]],
    metadatas: list[dict],
) -> None:
    """按文档稳定 ID 幂等写入，并删除本次重处理后多余的旧文本块。"""

    if not (len(chunks) == len(embeddings) == len(metadatas)):
        raise DocumentInputException("文本块、向量和元数据数量不一致")

    try:
        collection = _client().get_or_create_collection(name=_collection_name(kb_id))
        old_result = collection.get(where={"document_id": document_id}, include=[])
        old_ids = set(old_result["ids"])

        ids = [f"doc_{document_id}_chunk_{index}" for index in range(len(chunks))]
        trusted_metadatas = [
            {
                **metadata,
                "kb_id": kb_id,
                "document_id": document_id,
                "chunk_index": index,
            }
            for index, metadata in enumerate(metadatas)
        ]
        collection.upsert(
            ids=ids,
            documents=chunks,
            embeddings=embeddings,
            metadatas=trusted_metadatas,
        )

        stale_ids = list(old_ids - set(ids))
        if stale_ids:
            collection.delete(ids=stale_ids)
    except VectorStoreException:
        raise
    except Exception as exc:
        raise VectorStoreException("文档向量写入失败") from exc


def delete_document_chunks(kb_id: int, document_id: int) -> int:
    """只删除指定文档的向量，并返回实际删除数量。"""

    try:
        collection = _client().get_collection(name=_collection_name(kb_id))
        result = collection.get(where={"document_id": document_id}, include=[])
        ids = result["ids"]
        if ids:
            collection.delete(ids=ids)
        return len(ids)
    except NotFoundError:
        return 0
    except VectorStoreException:
        raise
    except Exception as exc:
        raise VectorStoreException("文档向量删除失败") from exc


def delete_collection(kb_id: int) -> None:
    """删除某个知识库对应的全部向量数据。"""

    name = _collection_name(kb_id)
    client = _client()
    if collection_exists(kb_id):
        client.delete_collection(name=name)


def collection_exists(kb_id: int) -> bool:
    """判断某个知识库对应的 Collection 是否存在。"""

    name = _collection_name(kb_id)
    try:
        _client().get_collection(name=name)
        return True
    except NotFoundError:
        return False
    except VectorStoreException:
        raise
    except Exception as exc:
        raise VectorStoreException("向量存储服务暂时不可用") from exc
