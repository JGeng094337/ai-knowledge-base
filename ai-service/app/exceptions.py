"""
自定义异常模块。

作用：
- 把不同类型的错误分清楚，例如配置错误、LLM 调用错误、文档处理错误。
- 让 main.py 和各个模块可以抛出清晰的业务异常。
- middleware.py 会把这些异常统一转成 JSON 响应。
"""


class AIServiceException(Exception):
    """AI 服务基础异常，其他自定义异常都继承它。"""


class ConfigurationException(AIServiceException):
    """配置错误，例如缺少 DEEPSEEK_API_KEY。"""


class LLMAPIException(AIServiceException):
    """LLM API 调用失败。"""


class EmbeddingException(AIServiceException):
    """Embedding 模型加载或向量生成失败。"""


class DocumentInputException(AIServiceException):
    """文档路径、格式、编码或内容不符合处理要求。"""


class VectorStoreException(AIServiceException):
    """ChromaDB 访问、写入或检索失败。"""


class DocumentProcessException(DocumentInputException):
    """兼容旧调用点的文档输入异常名称。"""


EmbeddingAPIException = EmbeddingException
