"""
RAG Prompt 模板模块。

Prompt 的核心目标：
- 告诉模型只能基于参考资料回答。
- 找不到资料时明确说不知道。
- 返回时尽量引用文档来源，减少幻觉。
"""

SYSTEM_PROMPT = """你是一个企业知识库助手。
只基于下面的参考资料回答问题。
如果参考资料中没有相关信息，请明确回答“知识库中没有找到相关信息”。
不要编造内容。回答时尽量引用具体的文档来源。"""


def build_rag_messages(question: str, references: list[dict]) -> list[dict[str, str]]:
    """
    根据检索结果构造 OpenAI messages。

    参数：
    - question：用户问题。
    - references：retriever 返回的参考资料列表。

    返回：
    - list[dict[str, str]]：可直接传给 LLMClient.chat 的 messages。
    """

    context_parts = []
    for index, item in enumerate(references, start=1):      # enumerate()是Python内置函数，它会同时提供:  当前元素的序号；当前元素本身。
        metadata = item.get("metadata", {})
        source = metadata.get("document_name", "unknown")
        chunk_index = metadata.get("chunk_index", "unknown")
        context_parts.append(
            f"[资料{index}] 来源: {source}, chunk: {chunk_index}\n{item['content']}"  # item["content"]：字段不存在会抛出 KeyError;  item.get("content", "")：字段不存在会返回空字符串。
        )

    context = "\n\n".join(context_parts)
    user_prompt = f"""参考资料：
{context}

用户问题：{question}"""

    # KNOWLEDGE_POINT: RAG Prompt - 把检索结果放进上下文，再让模型基于上下文回答。
    return [
        {"role": "system", "content": SYSTEM_PROMPT},
        {"role": "user", "content": user_prompt},
    ]

