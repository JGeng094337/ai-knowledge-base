# AI Knowledge Base · 多源文档 RAG 问答系统

一个面向个人知识管理与 AI 应用工程实践的会话式问答后端：Java 负责鉴权、资源权限、业务状态与消息持久化，Python 负责文档处理、向量检索、LangGraph 路由和大模型生成。

项目已经将普通问答与 RAG 问答收口到同一个 Conversation 业务入口，同时提供同步响应与 SSE 流式响应；两种方式共用可信历史、LangGraph 主链和问答对保存规则。

> 当前定位：可本地运行、可复现测试、可解释故障边界的 AI 应用开发项目。仓库提供的是后端与 AI 服务，不包含前端页面。

![系统架构](docs/images/architecture.svg)

## 项目解决什么问题

普通大模型聊天无法直接利用用户私有文档，而且一次性 HTTP 转发容易留下三个工程缺口：上下文不连续、跨用户资源边界不清晰、流式回答中途失败后数据库状态难以判断。

本项目围绕这些问题实现了一条完整业务链：

1. 用户通过 JWT 访问自己的知识库、文档和 Conversation。
2. 文档经 Loader、Splitter、本地 Embedding 后写入 ChromaDB，并保留可追溯的文档元数据。
3. Java 从数据库装载最近 20 条可信历史和 Conversation 绑定的 `kbId`，客户端不能伪造服务器文件路径或其他用户资源。
4. Python 使用 compiled LangGraph 判断进入普通生成还是 RAG 检索生成节点。
5. 同步与 SSE 回答都只有在完整问答对保存成功后才算业务成功。

## 核心亮点

| 设计点 | 实现方式 | 解决的问题 |
| --- | --- | --- |
| 统一会话入口 | `POST /api/conversations/{id}/chat` 与 `/chat/stream` | 避免普通聊天、RAG、历史记录形成互相独立的旁路接口 |
| 可信上下文 | JWT 解析用户身份，Java 校验 Conversation/KB/Document 归属并装载最近 20 条消息 | 防止客户端提交 `userId`、`filePath` 或其他用户资源标识造成越权 |
| LangGraph 路由 | 同步与流式接口复用同一张 compiled graph；有 `kbId` 时进入检索节点，否则直接生成 | 把普通 LLM 与 RAG 收敛为一个可扩展的 AI 编排入口 |
| 可追溯 RAG | 文档切分、本地 Embedding、Chroma Top-K 检索，metadata 保留 `kb_id`、`document_id`、名称和 chunk 序号 | 回答可以携带参考来源，检索质量和异常可以定位到具体文档块 |
| SSE 完整性协议 | Java 校验 `metadata -> token... -> [DONE]`，截留下游 DONE；保存成功后才发布 `completed` 和最终 `[DONE]` | 防止“客户端看到完成，但数据库没有完整 assistant 消息” |
| 跨资源生命周期 | 文档采用 `pending/processing/completed/failed/deleting/delete_failed` 状态，删除向量、文件和 MySQL 记录支持幂等重试 | 在 MySQL、Chroma 和文件系统无法使用单一事务时让失败状态可观察、可恢复 |
| 故障边界 | 区分 Python 400/5xx、连接拒绝、读取超时、SSE error/提前 EOF、事务回滚和并发删除 | 对外返回稳定错误，对内保留 cause 和日志证据，失败请求不产生半条问答记录 |
| 可复现环境 | Docker Compose 编排 MySQL、Java、Python及四个持久化卷 | 一条命令恢复完整运行环境，并验证数据库、上传文件、向量和模型缓存的重建持久性 |

## Conversation 问答主链

![Conversation 同步与 SSE 主链](docs/images/conversation-flow.svg)

### 同步问答

```http
POST /api/conversations/{conversationId}/chat
Authorization: Bearer <JWT>
Content-Type: application/json

{"message":"请根据我的资料总结项目的核心设计"}
```

Java 校验会话并准备历史，Python 完整生成响应后，Java 在短事务中重新锁定 Conversation，再成对保存 user/assistant 消息。如果 AI 调用在保存前失败，`saveExchange()` 不会执行；如果第二条 INSERT 失败，第一条 INSERT 会随事务回滚。

### SSE 流式问答

```http
POST /api/conversations/{conversationId}/chat/stream
Accept: text/event-stream
Authorization: Bearer <JWT>
Content-Type: application/json

{"message":"流式说明这份文档的主要结论"}
```

公开事件示例：

```text
event: metadata
data: {"model":"deepseek-v4-flash","source":"rag","references":[...]}

event: token
data: {"token":"这份"}

event: completed
data: {"userMessageId":101,"assistantMessageId":102}

data: [DONE]
```

HTTP 200 只表示 SSE 连接已经建立。只有收到 `completed` 和最终 `[DONE]`，才表示模型流完整且问答对已经成功持久化；流内 `error`、提前 EOF、客户端取消或数据库保存失败都不会发送 DONE。

## 技术架构

| 层次 | 技术与职责 |
| --- | --- |
| Java 业务服务 | Java 21、Spring Boot 3.5、Spring MVC、MyBatis-Plus、JWT、Bean Validation、SseEmitter |
| Python AI 服务 | Python 3.12、FastAPI、Pydantic、OpenAI SDK 兼容客户端、LangGraph、StreamingResponse |
| RAG | sentence-transformers `all-MiniLM-L6-v2`、ChromaDB、文本切分、Top-K 检索、Prompt 上下文拼接 |
| 数据与文件 | MySQL 8.4 保存业务实体；ChromaDB 保存向量；共享上传目录保存原始文档 |
| 工程化 | Maven、Pytest、Dockerfile、Docker Compose、健康检查、环境变量配置 |

### 数据边界

- MySQL：用户、知识库、文档、Conversation 和 Message。
- ChromaDB：按知识库隔离 Collection，chunk ID 使用稳定的 `doc_{document_id}_chunk_{chunk_index}`，重试采用 upsert。
- 上传目录：Java 与 Python 在 Compose 中挂载同一个命名卷；客户端只提交 `documentId + kbId`，真实路径由 Java 查询可信 Document 后传给 Python。
- LLM 密钥、数据库密码和 JWT 签名密钥都来自环境变量，不写入源码。

## 主要 API

| 模块 | 方法 | 路径 | 作用 |
| --- | --- | --- | --- |
| 认证 | POST | `/api/auth/register` | 注册用户 |
| 认证 | POST | `/api/auth/login` | 登录并签发 JWT |
| 知识库 | POST/GET/PUT/DELETE | `/api/knowledge-bases/**` | 管理当前用户知识库 |
| 文档 | POST | `/api/documents/upload` | 上传文件并创建 pending 文档记录 |
| 文档处理 | POST | `/api/ai/documents/process` | 校验归属后触发切分、Embedding 和 Chroma 入库 |
| 文档 | DELETE | `/api/documents/{id}` | 幂等清理向量、文件与业务记录 |
| Conversation | POST/GET/DELETE | `/api/conversations/**` | 创建、查询与逻辑删除会话 |
| 同步聊天 | POST | `/api/conversations/{id}/chat` | 使用历史和 LangGraph 生成并保存完整问答对 |
| 流式聊天 | POST | `/api/conversations/{id}/chat/stream` | 使用同一主链生成 SSE，保存成功后结束 |
| 健康检查 | GET | `/api/ai/health` | 验证 Java 到 Python 的内部调用链 |

完整契约和内部 Python API 见 [详细运行与接口手册](PROJECT_README.md)。

## 快速启动

### 环境要求

- Java 21
- Maven Wrapper（仓库已提供）
- Docker Desktop / Docker Compose
- 可用的 DeepSeek API Key（或兼容 OpenAI SDK 协议的模型服务）

### 使用 Docker Compose

1. 复制环境变量样例：

```powershell
Copy-Item .env.example .env
```

2. 修改 `.env` 中的 `MYSQL_ROOT_PASSWORD`、`JWT_SECRET` 和 `DEEPSEEK_API_KEY`。生成 JWT 密钥示例：

```powershell
$bytes = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
[Convert]::ToBase64String($bytes)
```

3. 打包 Java 并启动：

```powershell
.\mvnw.cmd -DskipTests package
docker compose up --build -d
docker compose ps
Invoke-RestMethod 'http://127.0.0.1:8080/api/ai/health'
```

Compose 会创建 `mysql_data`、`shared_uploads`、`chroma_data`、`huggingface_cache` 四个命名卷。普通 `docker compose down` 不删除业务数据；`docker compose down -v` 会删除卷，请谨慎使用。

本地分别运行 Java/Python、数据库建表以及端口说明见 [PROJECT_README.md](PROJECT_README.md)。

## 测试与验证

当前自动化测试基线为 **126 项**：

- Java：80 项，覆盖鉴权、资源归属、HTTP 异常翻译、Conversation 上下文、同步保存、SSE 协议/会话/编排、文档生命周期等。
- Python：33 项，覆盖 Loader/Splitter、Chroma 存取、LangGraph 路由、接口错误边界、计时日志与中间件。
- 测试数据初始化器：13 项，覆盖删除确认、卷名白名单、API 初始化编排与数量不变量。

```powershell
# Java
.\mvnw.cmd test

# Python AI 服务
.\ai-service\.venv\Scripts\python.exe -m pytest -q ai-service\tests

# 本地测试数据初始化器
.\ai-service\.venv\Scripts\python.exe -m pytest -q scripts\tests\test_reset_test_data.py
```

阶段 3 还完成了真实故障注入和副作用核对：Python 停服、HTTP 400、读取超时、SSE error/提前 EOF、第二条 INSERT 失败事务回滚、聊天与删除并发竞争，以及 Compose 重建后的 MySQL/上传文件/Chroma/模型缓存持久性。

### 可重复测试数据

`scripts/reset_test_data.py` 可以重建本地演示数据，最终严格生成 100 条 MySQL 记录（2 用户、4 知识库、4 文档、10 Conversation、80 Message），并通过真实 API 完成文档处理与一次 RAG Chat。该脚本会删除当前项目的业务数据卷，必须显式传入 `--confirm-reset`；具体说明见详细手册。

## 目录结构

```text
ai-knowledge-base/
├── src/main/java/...                # Spring Boot 业务服务
├── src/test/java/...                # Java 自动化测试
├── ai-service/app/
│   ├── agent/                       # LangGraph 状态、路由和节点
│   ├── rag/                         # Loader / Splitter / Embedding / Chroma / Retriever
│   ├── llm/                         # 大模型同步与流式客户端
│   └── main.py                      # FastAPI 内部接口
├── ai-service/tests/                # Python 自动化测试
├── scripts/                         # 可重复测试数据初始化器
├── docker/mysql/init.sql            # 空卷数据库初始化
├── docker-compose.yml
├── PROJECT_README.md                # 详细运行、接口与边界手册
└── README.md                        # GitHub 项目展示页
```

## 当前边界与后续方向

已经实现并验证：统一 Conversation 同步/SSE 主入口、历史持久化、LangGraph 确定性路由、RAG 来源、跨服务异常翻译、SSE 完整性协议、文档幂等生命周期、Compose 持久化和自动化测试。

需要继续改进：

- 当前 LangGraph 是确定性条件路由，并非可自主循环选择工具的完整 ReAct Agent。
- 单机项目使用本地 ChromaDB、本地 Embedding 模型和单实例服务；企业场景还需要对象存储、托管向量数据库、多实例共享状态、队列与可观测平台。
- 当前文档删除采用显式状态和幂等重试实现最终收敛，不是跨 MySQL、Chroma 和文件系统的强事务。
- 当前没有前端页面，使用 Apifox/curl 调试接口；后续可以补充 Conversation 列表、文档管理和 SSE 聊天界面。
- 检索仍可继续增加阈值策略、Rerank、离线评测集和回答质量指标。

## 延伸文档

- [详细运行与接口手册](PROJECT_README.md)
- `docker-compose.yml`：三服务编排和持久化卷定义
- `.env.example`：公开环境变量模板
