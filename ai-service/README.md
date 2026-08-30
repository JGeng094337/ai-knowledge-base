# Python AI 服务

该目录是AI知识库项目的FastAPI服务，负责文档读取与切分、本地Embedding、Chroma持久化、RAG检索、DeepSeek兼容聊天接口和SSE流式输出。它由Java后端作为内部服务调用，不负责外部用户身份鉴权。

## 本地启动

```powershell
cd D:\Learn\demo-ai-Agent\ai-knowledge-base\ai-service
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

主要环境变量见 `.env.example`。本地默认Chroma目录为 `./chroma_data`，运行前需要配置有效的LLM API参数。

Compose运行时不挂载源码目录，而是使用`ai-service/Dockerfile`构建镜像；上传目录挂载到`/data/uploads`，Chroma挂载到`/data/chroma`，Hugging Face模型缓存挂载到`/data/huggingface`。镜像明确安装CPU版Torch，避免为本地Embedding拉入无用的CUDA运行库。

## 内部接口

| 方法 | 路径 | 作用 |
| --- | --- | --- |
| GET | `/health` | 健康检查 |
| POST | `/documents/process` | 读取、切分、Embedding并按文档写入Chroma |
| DELETE | `/documents/{document_id}/vectors?kb_id={kb_id}` | 幂等删除指定文档向量 |
| POST | `/agent/chat` | 通过compiled LangGraph处理有序历史与当前问题 |
| POST | `/agent/chat/stream` | 通过同一compiled LangGraph处理有序历史并输出SSE |

文档处理请求由Java在完成JWT与资源归属校验后构造：

```json
{
  "document_id": 12,
  "kb_id": 4,
  "file_path": "服务器内部文件路径",
  "original_name": "example.txt"
}
```

处理成功返回：

```json
{
  "document_id": 12,
  "kb_id": 4,
  "chunk_count": 3,
  "status": "completed"
}
```

## Chroma写入与删除语义

- Collection按知识库命名为 `kb_{kb_id}`。
- Chunk稳定ID为 `doc_{document_id}_chunk_{chunk_index}`。
- 重处理使用 `upsert` 覆盖相同ID，并删除不再存在的旧尾块。
- metadata包含 `kb_id`、`document_id`、`document_name`、`chunk_index`，不写入 `file_path` 或绝对 `source`。
- 文档删除只匹配metadata中的 `document_id`，不会删除同Collection的其他文档。
- Collection不存在、目标文档不存在或重复删除时返回 `deleted_count=0` 与成功状态；最终目标“该文档向量不存在”已经满足。

## 测试

```powershell
.\.venv\Scripts\python.exe -m pytest -v
.\.venv\Scripts\python.exe -m compileall -q app tests
```

阶段3入口收口后的自动化回归为32项pytest通过。Compose还通过正式Java接口完成了空卷注册、知识库创建、上传、Python处理和Chroma写入，并在容器重建后核对MySQL、文件、向量与模型缓存仍存在。

## Agent真实边界

`/agent/chat`与`/agent/chat/stream`都接收Java提供的可信、有界历史，并执行同一张compiled LangGraph。非流式generate节点直接调用完整LLM响应；流式generate节点准备同一份最终messages，再由流式接口逐token生成。两者都是确定性问候/RAG条件分流，不应描述成完整ReAct Agent。

Java已完成Python非2xx、连接与读取超时映射，以及SSE流内错误和提前EOF治理。Python对5xx与SSE发送固定公开消息，原始异常只保留在服务端日志；空模型回答会失败而不是作为成功结果返回。产品前端不直接调用Python，也不再通过Java `/api/ai/chat*`使用无状态聊天；统一使用Conversation同步或流式入口。性能日志不会记录Prompt、问题、文档正文、回答或token。
