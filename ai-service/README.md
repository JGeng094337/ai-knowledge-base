# Python AI 服务

该目录是AI知识库项目的FastAPI服务，负责文档读取与切分、本地Embedding、Chroma持久化、RAG检索、DeepSeek兼容聊天接口和SSE流式输出。它由Java后端作为内部服务调用，不负责外部用户身份鉴权。

## 本地启动

```powershell
cd D:\Learn\demo-ai-Agent\ai-knowledge-base\ai-service
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

主要环境变量见 `.env.example`。本地默认Chroma目录为 `./chroma_data`，运行前需要配置有效的LLM API参数。

## 内部接口

| 方法 | 路径 | 作用 |
| --- | --- | --- |
| GET | `/health` | 健康检查 |
| POST | `/documents/process` | 读取、切分、Embedding并按文档写入Chroma |
| DELETE | `/documents/{document_id}/vectors?kb_id={kb_id}` | 幂等删除指定文档向量 |
| POST | `/chat` | 普通聊天或按 `kb_id` 进入RAG |
| POST | `/chat/rag` | 强制RAG问答 |
| POST | `/chat/stream` | SSE流式问答 |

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

阶段2.5的自动化回归结果为15项pytest通过，`compileall`通过。该结果证明受控测试场景，不替代真实Java/MySQL/文件/Chroma联调。

## Agent真实边界

`app/agent/graph.py`中已经构建并编译LangGraph路由图，但当前FastAPI HTTP入口没有调用 `compiled_graph.invoke()`。`/chat/stream`只调用 `prepare_stream_context()`，手动判断是否需要RAG并准备messages。因此当前实现是确定性路由骨架，不是已经接入HTTP主链的完整LangGraph Agent。

Java对Python非2xx响应、连接与读取超时、SSE中途错误和提前EOF的统一治理，以及Compose最终验证，保留到阶段3。
