"""
Embedding 向量化模块 — 本地模型版。

KNOWLEDGE_POINT: Embedding — 把文字映射成高维向量，语义相近的文本在向量空间距离更近。

为什么用本地模型而不是调 API：
1. DeepSeek 目前没有稳定的 Embedding API（2026年7月实测返回404）。
2. 本地模型零网络延迟、零 API 费用、离线也能跑。
3. sentence-transformers 是工业界做 Embedding 的事实标准库。
4. 面试时可以展示你理解"何时用 API、何时用本地模型"的工程判断。
"""

from app.exceptions import EmbeddingAPIException

# KNOWLEDGE_POINT: 本地 Embedding 模型 — all-MiniLM-L6-v2 是入门首选
# 维度：384（比 OpenAI 的 1536 小，但速度快、内存占用低，适合学习和中小项目）
# 语言：英文为主，中文也能用（但不如专门的中文模型）
# 如果后续需要更好的中文效果，可以换成 BAAI/bge-small-zh-v1.5
_MODEL_NAME = "all-MiniLM-L6-v2"

# 模型实例缓存，避免每次调用都重新加载（加载一次要 1-3 秒）
_model = None


def _get_model():
    """懒加载句子转换模型。

    首次调用时从 HuggingFace 下载模型（约 90MB），之后缓存在内存中。
    """
    global _model
    if _model is None:
        try:
            from sentence_transformers import SentenceTransformer
        except ImportError:
            raise EmbeddingAPIException(
                "缺少 sentence-transformers 依赖，请执行: pip install sentence-transformers"
            )
        # KNOWLEDGE_POINT: 模型加载 — encode 是核心方法，把文本转成浮点数列表
        _model = SentenceTransformer(_MODEL_NAME)
    return _model


def embed_texts(texts: list[str]) -> list[list[float]]:
    """
    批量生成文本向量（本地模型）。

    参数：
    - texts：待向量化的文本块列表。

    返回：
    - list[list[float]]：每段文本对应一个 384 维的浮点数向量。

    调用示例：
    >>> vectors = embed_texts(["你好", "Hello world"])
    >>> len(vectors[0])
    384
    """
    if not texts:
        return []

    try:
        model = _get_model()
        # KNOWLEDGE_POINT: encode 返回 numpy 数组，tolist() 转成 Python 列表
        embeddings = model.encode(texts, show_progress_bar=False)
        return [emb.tolist() for emb in embeddings]
    except EmbeddingAPIException:
        raise
    except Exception as exc:
        raise EmbeddingAPIException(f"Embedding 生成失败：{exc}") from exc
