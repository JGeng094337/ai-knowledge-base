"""
向量检索模块。

流程：用户问题 -> Embedding -> ChromaDB 相似度检索 -> 返回 top_k 文档片段。
"""

import logging
import time

from app.exceptions import DocumentInputException, VectorStoreException
from app.rag.embedder import embed_texts
from app.rag.store import _client, _collection_name


logger = logging.getLogger(__name__)


def retrieve(query: str, kb_id: int, top_k: int = 5) -> list[dict]:
    """
    从指定知识库中检索与问题最相关的文本片段。

    参数：
    - query：用户问题。
    - kb_id：知识库 ID。
    - top_k：返回最相似的几个 chunk，入门阶段用 5，避免上下文过长。

    返回：
    - list[dict]：每个元素包含 content、score、metadata。
    """

    if not query.strip():
        raise DocumentInputException("检索问题不能为空")

    # KNOWLEDGE_POINT: 查询向量化 - 检索前先把用户问题变成向量。
    started = time.perf_counter()
    try:
        query_embedding = embed_texts([query])[0]
    finally:
        logger.info(
            "RAG阶段完成，阶段=%s，耗时毫秒=%.2f",
            "query_embedding",
            (time.perf_counter() - started) * 1000,
        )

    started = time.perf_counter()
    try:
        collection = _client().get_collection(name=_collection_name(kb_id))
        result = collection.query(query_embeddings=[query_embedding], n_results=top_k)
    except Exception as exc:
        raise VectorStoreException("向量检索暂时不可用") from exc
    finally:
        logger.info(
            "RAG阶段完成，阶段=%s，耗时毫秒=%.2f",
            "chroma_query",
            (time.perf_counter() - started) * 1000,
        )

    documents = result.get("documents", [[]])[0]
    distances = result.get("distances", [[]])[0]
    metadatas = result.get("metadatas", [[]])[0]

    references: list[dict] = []
    for content, distance, metadata in zip(documents, distances, metadatas):
        # Chroma 默认距离越小越相似。这里转成 0-1 左右的 score，便于接口展示。
        score = 1 / (1 + float(distance))
        references.append({"content": content, "score": score, "metadata": metadata or {}})
    return references
