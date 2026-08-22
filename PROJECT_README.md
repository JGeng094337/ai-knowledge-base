# 多源文档知识库 RAG 问答系统

一个基于 Spring Boot + FastAPI + 本地 Embedding + ChromaDB 的 AI 知识库问答项目，支持用户登录、知识库管理、文档上传、RAG 检索问答、LangGraph Agent 路由、SSE 流式输出和对话历史持久化。

## 架构图

```text
┌──────────────┐
│  API Client  │
│ Postman/前端 │
└──────┬───────┘
       │ HTTP + JWT
       ▼
┌──────────────────────────────┐
│ Java Spring Boot Backend      │
│ - 用户认证 / JWT 拦截器        │
│ - 知识库 / 文档 / 对话 / 消息  │
│ - 调用 Python AI 服务          │
└──────┬───────────────┬───────┘
       │ JDBC          │ HTTP
       ▼               ▼
┌──────────────┐   ┌───────────────────────────┐
│ MySQL 8.4    │   │ Python FastAPI AI Service  │
│ 业务数据      │   │ - LLM Client               │
│ 用户/知识库   │   │ - RAG Retriever            │
│ 文档/对话消息 │   │ - LangGraph Agent           │
└──────────────┘   │ - SSE Streaming            │
                   └──────────────┬────────────┘
                                  │ 本地向量持久化
                                  ▼
                         ┌────────────────┐
                         │ ChromaDB Local │
                         │ ./chroma_data  │
                         └────────────────┘
```

## 技术栈

| 模块 | 技术 |
| --- | --- |
| Java 后端 | Spring Boot 3.5.14、MyBatis-Plus、MySQL、JWT、Knife4j |
| Python AI 服务 | FastAPI、Pydantic、OpenAI SDK 兼容客户端、LangGraph |
| RAG | sentence-transformers、all-MiniLM-L6-v2、ChromaDB、文本切分、引用溯源 |
| 流式输出 | Server-Sent Events，Java SseEmitter，FastAPI StreamingResponse |
| 工程化 | Maven、Dockerfile、Docker Compose、环境变量配置 |

## 本地开发启动

### 1. 启动 MySQL

创建数据库：

```sql
CREATE DATABASE ai_knowledge_base DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

对话模块新增表：

```sql
CREATE TABLE conversation (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  kb_id BIGINT NULL,
  title VARCHAR(255) NOT NULL,
  is_deleted TINYINT DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE message (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  conversation_id BIGINT NOT NULL,
  role VARCHAR(20) NOT NULL,
  content TEXT NOT NULL,
  is_deleted TINYINT DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_message_conversation_id (conversation_id)
);
```

### 2. 启动 Python AI 服务

```bash
cd ai-service
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
copy .env.example .env
uvicorn app.main:app --host 127.0.0.1 --port 8000
```

说明：

- LLM 聊天需要在 `.env` 中配置 `DEEPSEEK_API_KEY`。
- Embedding 不使用 DeepSeek API，使用本地 `sentence-transformers/all-MiniLM-L6-v2`。
- 第一次运行本地 Embedding 可能会下载模型文件。

### 3. 启动 Java 后端

Java 不再从源码读取数据库密码和 JWT 密钥。PowerShell 启动前先设置：

```powershell
$env:DB_PASSWORD="你的本地 MySQL 密码"
$env:JWT_SECRET="至少 32 字节随机值的 Base64 编码"
```

然后执行：

```powershell
mvnw.cmd -DskipTests compile
mvnw.cmd spring-boot:run
```

默认配置：

- Java 后端：http://127.0.0.1:8080
- Python AI 服务：http://127.0.0.1:8000
- MySQL：127.0.0.1:3306

## Docker Compose 启动

先打包 Java jar：

```bash
mvnw.cmd -DskipTests package
```

将根目录 `.env.example` 复制为 `.env` 并替换占位值，同时确认 `ai-service/.env` 已存在，然后启动：

```bash
docker compose up --build
```

服务端口：

| 服务 | 地址 |
| --- | --- |
| Java Spring Boot | http://127.0.0.1:8080 |
| Python FastAPI | 仅 Compose 内网 `ai-service:8000`，避免绕过 Java 鉴权 |
| MySQL | 仅宿主机回环地址 127.0.0.1:3306 |

## API 接口清单

| 模块 | 方法 | 路径 | 说明 | 是否需要 JWT |
| --- | --- | --- | --- | --- |
| 认证 | POST | `/api/auth/register` | 用户注册 | 否 |
| 认证 | POST | `/api/auth/login` | 用户登录，返回 JWT 和脱敏用户信息 | 否 |
| 知识库 | POST | `/api/knowledge-bases` | 创建知识库 | 是 |
| 知识库 | GET | `/api/knowledge-bases` | 查询知识库列表 | 是 |
| 知识库 | GET | `/api/knowledge-bases/{id}` | 查询单个知识库 | 是 |
| 知识库 | PUT | `/api/knowledge-bases` | 更新知识库 | 是 |
| 知识库 | DELETE | `/api/knowledge-bases/{id}` | 删除知识库 | 是 |
| 文档 | POST | `/api/documents/upload` | 上传文档 | 是 |
| 文档 | GET | `/api/documents` | 查询文档列表 | 是 |
| 文档 | DELETE | `/api/documents/{id}` | 删除文档 | 是 |
| AI | GET | `/api/ai/health` | Java 调 Python 健康检查 | 否 |
| AI | POST | `/api/ai/chat` | 普通聊天或 RAG 问答 | 是 |
| AI | POST | `/api/ai/chat/rag` | 指定知识库的 RAG 问答 | 是 |
| AI | POST | `/api/ai/chat/stream` | SSE 流式聊天 | 是 |
| AI | POST | `/api/ai/documents/process` | 按 `document_id + kb_id` 触发文档入库 | 是 |
| 对话 | POST | `/api/conversations` | 创建对话 | 是 |
| 对话 | GET | `/api/conversations` | 当前用户对话列表 | 是 |
| 对话 | GET | `/api/conversations/{id}` | 对话详情，含消息列表 | 是 |
| 对话 | DELETE | `/api/conversations/{id}` | 删除对话 | 是 |
| 消息 | POST | `/api/messages` | 追加消息 | 是 |
| 消息 | GET | `/api/messages/conversation/{conversationId}` | 查询对话消息列表 | 是 |
| Python AI | GET | `/health` | FastAPI 健康检查 | 否 |
| Python AI | POST | `/chat` | LLM/RAG 非流式问答 | Java 内部调用 |
| Python AI | POST | `/chat/rag` | RAG 问答 | Java 内部调用 |
| Python AI | POST | `/chat/stream` | SSE 流式问答 | Java 内部调用 |
| Python AI | POST | `/documents/process` | 文档切分、Embedding、入库 | Java 内部调用 |
| Python AI | DELETE | `/documents/{document_id}/vectors?kb_id={kb_id}` | 按文档幂等删除向量 | Java 内部调用 |

## 文档处理与删除生命周期

文档入库采用两步流程，上传成功不等于已经完成向量化：

1. `POST /api/documents/upload` 保存物理文件并创建 MySQL `document` 记录，初始状态为 `pending`。
2. `POST /api/ai/documents/process` 只接收当前用户可见的 `document_id + kb_id`。Java 校验用户、知识库和文档归属后，从数据库取得可信 `file_path` 与 `original_name`，再调用 Python 内部接口。

Java 调用 Python `/documents/process` 的内部请求契约为：

```json
{
  "document_id": 12,
  "kb_id": 4,
  "file_path": "服务器内部文件路径",
  "original_name": "example.txt"
}
```

客户端不能提交 `file_path`。Python 使用稳定 ID `doc_{document_id}_chunk_{chunk_index}` 写入 Chroma；同一文档重试时执行 `upsert`，并删除本次缩短后遗留的旧尾块，因此不会因重试追加重复向量。Chroma metadata 只保留 `kb_id`、`document_id`、`document_name` 与 `chunk_index`，不保存服务器绝对路径。

Document 当前使用六种状态：

| 状态 | 含义 |
| --- | --- |
| `pending` | 文件已上传，尚未处理 |
| `processing` | 已抢占处理权，正在调用 Python |
| `completed` | 处理完成，`chunk_count` 已回写 |
| `failed` | 处理失败，允许重试 |
| `deleting` | 已抢占删除权，正在清理跨资源数据 |
| `delete_failed` | 删除未全部完成，允许幂等重试 |

删除文档时，Java依次执行：按 `document_id` 删除 Chroma 向量、删除上传目录内的物理文件、将 MySQL 记录逻辑删除。Python的零删除结果和Java的 `Files.deleteIfExists()`都视为目标已满足，使部分成功后的重试能够继续收敛。物理路径在删除前会规范化并校验必须位于上传目录内。

## 当前真实边界

- LangGraph图已经构建和编译，但当前HTTP入口没有执行 `compiled_graph.invoke()`；SSE入口只复用 `prepare_stream_context()` 做确定性问候/RAG分流，不能描述为完整Agent运行时。
- Conversation与Message能够持久化和查询，但历史消息尚未自动装入AI请求链。
- Java对Python非2xx响应的最终错误映射、连接/读取超时、SSE中途错误与提前EOF、Compose最终启动验证保留到阶段3完成。
- 当前删除编排跨越MySQL、Chroma和文件系统，不是单个数据库事务；通过显式状态与幂等重试收敛，不能宣称具备强事务一致性。

## 目录结构

```text
ai-knowledge-base
├── Dockerfile
├── docker-compose.yml
├── PROJECT_README.md
├── pom.xml
├── src/main/java/org/example/aiknowledgebase
│   ├── client              # Java 调 Python AI 服务的 HTTP 客户端
│   ├── common              # 统一响应、JWT 工具、全局异常、自动填充时间
│   ├── config              # WebMvc、MyBatis-Plus、Knife4j 配置
│   ├── controller          # REST API 控制器
│   ├── dto                 # 请求/响应数据传输对象
│   ├── entity              # 数据库实体类
│   ├── interceptor         # JWT 拦截器
│   ├── mapper              # MyBatis-Plus Mapper
│   └── service             # 业务接口与实现
└── ai-service
    ├── Dockerfile
    ├── app
    │   ├── agent           # LangGraph Agent 编排
    │   ├── llm             # 大模型客户端
    │   ├── rag             # 文档加载、切分、Embedding、向量库、检索、Prompt
    │   └── main.py         # FastAPI 入口
    ├── chroma_data         # ChromaDB 本地持久化目录
    └── requirements.txt
```

## 学习提示

- `Conversation` 和 `Message` 是典型的一对多关系：一个对话包含多条消息。
- JWT 鉴权的关键点不是“前端传 userId”，而是后端从 Token 中解析 userId。
- SSE 适合 AI 逐 token 输出，用户不用等完整回答生成完才看到内容。
- Docker Compose 的价值是把 MySQL、Java、Python 三个服务用一条命令组合启动，便于演示和部署。
