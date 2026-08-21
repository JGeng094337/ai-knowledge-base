"""
文本切分模块。

KNOWLEDGE_POINT: chunk_size/overlap
RAG 不直接把整篇文档塞给模型，而是先切成多个可检索的小块。
检索时只取最相关的几个 chunk 拼进 Prompt，这样可以降低 token 消耗，也能让引用来源更清晰。
"""

from app.exceptions import DocumentInputException


def split_text(text: str) -> list[str]:
    """
    把长文本切成多个 chunk。

    Args:
        text: 从 TXT/MD/PDF 中读取出来的原始文本。

    Returns:
        切分后的文本块列表。

    KNOWLEDGE_POINT:
    - chunk_size=500：每块大约 500 个字符，适合当前入门项目。
    - chunk_overlap=100：相邻块重叠 100 个字符，减少答案刚好被切断的概率。
    - step=400：每次向后移动 400 个字符，因为 500 - 100 = 400。

    为什么不用 langchain-text-splitters：
    当前项目引入 langgraph>=1.2.0 后会安装 langchain-core 1.x；
    但 langchain-text-splitters 0.3.8 要求 langchain-core<1.0.0，pip check 会报依赖冲突。
    这里的切分逻辑很简单，项目内置实现更稳定，也更适合学习阶段理解原理。
    """

    clean_text: str = text.strip()
    if not clean_text:
        raise DocumentInputException("文档内容为空，无法切分")

    chunk_size: int = 500
    chunk_overlap: int = 100
    step: int = chunk_size - chunk_overlap

    chunks: list[str] = []
    start: int = 0

    while start < len(clean_text):
        end: int = start + chunk_size
        chunk: str = clean_text[start:end].strip()
        if chunk:
            chunks.append(chunk)
        if end >= len(clean_text):
            break
        start += step

    return chunks
