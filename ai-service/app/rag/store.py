"""
向量存储模块。

使用 ChromaDB PersistentClient，把向量数据持久化到 ./chroma_data。
"""

from app.config import get_settings
from app.exceptions import DocumentInputException, VectorStoreException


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


def store_chunks(kb_id: int, chunks: list[str], embeddings: list[list[float]], metadatas: list[dict]) -> None:
    """
    把文本块、向量和元数据写入 Chroma Collection。

    KNOWLEDGE_POINT: Collection - 可以理解成向量库里的“一张表”，这里按 kb_id 隔离不同知识库。
    """

    if len(chunks) != len(embeddings):
        raise DocumentInputException("文本块数量和向量数量不一致")
    try:
        collection = _client().get_or_create_collection(name=_collection_name(kb_id))
        ids = [f"kb_{kb_id}_chunk_{index}" for index in range(len(chunks))]
        collection.upsert(ids=ids, documents=chunks, embeddings=embeddings, metadatas=metadatas)
    except VectorStoreException:
        raise
    except Exception as exc:
        raise VectorStoreException("向量写入失败") from exc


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
    except Exception:
        return False
