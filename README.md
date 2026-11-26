# 个人RAG知识库说明

一个基于 Spring Boot 3、Spring AI、SQLite 和 MyBatis-Plus 的知识库问答后端项目。支持流式对话、会话管理与历史归档、短期聊天记忆、文档向量化上传与 RAG 检索增强，以及历史摘要压缩。会话、历史、摘要、聊天记忆和向量数据统一存放在本地 SQLite 文件中，无需额外部署 Redis 或 Elasticsearch。

> 更详细的部署说明（配置项含义、生产部署建议、常见问题等）见 [DEPLOYMENT.md](DEPLOYMENT.md)。

## 1. 环境要求

| 项目 | 要求 |
| --- | --- |
| 操作系统 | Windows 10/11 或 Linux |
| JDK | Java 17 |
| 构建工具 | Maven 3.9+ |
| 端口 | `8080` 未被占用 |
| 数据库 | 无需安装，SQLite 由 `sqlite-jdbc` 直接读写本地文件 |
| 聊天模型 | 一个 OpenAI 兼容、支持流式输出的 Chat Completions 服务 |
| Embedding 模型 | 本地 Ollama，或任意 OpenAI 兼容的 Embedding 服务 |
| 网络 | 能访问所配置的模型服务 |

## 2. 启动步骤

### 2.1 获取代码

```powershell
git clone https://github.com/0329zdn/vector-repository-lite
# 或者直接解压源码压缩包
cd vector-repository
```

### 2.2 创建模型配置文件

`src/main/resources/application-api.yaml` 未纳入版本控制，克隆后不存在，必须自行创建：

```yaml
spring:
  ai:
    model:
      chat: openai
      embedding: openai   # 本例 embedding 走硅基流动（OpenAI 兼容接口）

    openai:
      base-url: ${OPENAI_BASE_URL:https://your-openai-compatible-base-url}
      api-key: ${OPENAI_API_KEY:replace-with-your-api-key}

      chat:
        options:
          model: ${OPENAI_CHAT_MODEL:replace-with-your-chat-model}

      embedding:
        # embedding 单独走硅基流动，地址和密钥与聊天服务不同
        base-url: ${SILICONFLOW_BASE_URL:https://api.siliconflow.cn}
        api-key: ${SILICONFLOW_API_KEY:replace-with-your-api-key}
        options:
          model: ${SILICONFLOW_EMBEDDING_MODEL:BAAI/bge-m3}

    ollama:
      base-url: ${OLLAMA_BASE_URL:http://127.0.0.1:11434}
      embedding:
        options:
          model: ${OLLAMA_EMBEDDING_MODEL:qwen3-embedding:0.6b}
```

### 2.3 设置模型服务凭证

PowerShell：

```powershell
$env:OPENAI_BASE_URL="https://your-openai-compatible-base-url"
$env:OPENAI_API_KEY="your-api-key"
$env:OPENAI_CHAT_MODEL="your-chat-model"

# Embedding 走硅基流动
$env:SILICONFLOW_BASE_URL="https://api.siliconflow.cn"
$env:SILICONFLOW_API_KEY="your-siliconflow-api-key"
$env:SILICONFLOW_EMBEDDING_MODEL="BAAI/bge-m3"
```

Bash：

```bash
export OPENAI_BASE_URL="https://your-openai-compatible-base-url"
export OPENAI_API_KEY="your-api-key"
export OPENAI_CHAT_MODEL="your-chat-model"

# Embedding 走硅基流动
export SILICONFLOW_BASE_URL="https://api.siliconflow.cn"
export SILICONFLOW_API_KEY="your-siliconflow-api-key"
export SILICONFLOW_EMBEDDING_MODEL="BAAI/bge-m3"
```

如果 Embedding 走本地 Ollama，先启动 Ollama 并拉取模型：

```powershell
ollama pull qwen3-embedding:0.6b
ollama list
```

### 2.4 启动服务

```powershell
mvn spring-boot:run
```

首次启动会自动创建 `data/` 目录、SQLite 数据库文件和所有表，并监听 `8080` 端口。

### 2.5 验证启动

创建会话：

```powershell
curl.exe -X POST http://localhost:8080/ai/session/create
```

从返回的 `data.sessionId` 取出会话 ID，发起流式聊天：

```powershell
curl.exe -N -X POST http://localhost:8080/ai/chat/stream `
  -H "Content-Type: application/json" `
  -d "{\"sessionId\":\"<sessionId>\",\"question\":\"你好\"}"
```

能看到流式 `eventType` 事件即启动成功。

### 2.6 可选：使用本地 LM Studio

```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=lmstudio
```

`LMSTUDIO_BASE_URL` 只写到 `http://localhost:1234`，不要带 `/v1`。

## 3. 账号口令

本系统没有登录、注册或用户体系，所有 HTTP 接口均无需账号口令即可调用，也没有默认管理员账号。

需要凭证的是外部模型服务：

| 对象 | 是否需要账号口令 | 配置方式 |
| --- | --- | --- |
| 本系统接口 | 否 | 无 |
| SQLite 数据库 | 否 | 无需用户名密码 |
| 聊天模型（OpenAI 兼容） | 是，需要 API Key | `OPENAI_API_KEY` |
| Embedding（硅基流动，OpenAI 兼容） | 是，需要 API Key | `SILICONFLOW_API_KEY` |
| Ollama（本地） | 否 | 只需保证服务已启动 |
| LM Studio（本地） | 否 | `api-key` 填占位值 `lm-studio` 即可 |

真实 API Key 只放在本地环境变量或未入库的 `application-api.yaml` 中，不要提交到仓库。

## 4. 已知问题

1. **`application-api.yaml` 不在仓库中（为了防止api泄露）**：忘记创建时服务可能启动失败，或虽然启动但聊天、向量化因缺少模型配置而不可用，不过这是权衡后的取舍
2. **表结构变更不会自动迁移**：`schema.sql` 只创建缺失的表，不会修改已有表的列。升级后需要删除 `data/` 下的数据库重新生成，或手动迁移。
3. **p6spy 会把完整 SQL 打印到控制台**：日志较多；不需要时把驱动改回 `org.sqlite.JDBC`，并去掉连接串中的 `p6spy:` 前缀，不过这是为了显示方便
4. **更换 Embedding 模型会导致旧向量不可用**：维度不一致的向量在检索时会被跳过，需要删除知识库并重新上传文档，这个是个必然存在的问题，不同向量化的模型可能对于同一个向量的向量化也不同
5. **知识库上传是异步的**：上传接口返回 `taskId`，需要轮询 `/ai/kb/task` 查看解析和向量化进度；单个文件上限 10MB，仅支持 `txt`、`md`、`pdf`、`ppt`、`pptx`。
6. **历史摘要压缩是异步的**：默认未压缩历史达到 10 条才触发，摘要达到 5 条后会再压缩，因此不会立即出现在下一次对话中。
7. **SQLite 同一时刻只允许一个写事务**：连接池较小，不适合高并发写入场景，但是当前场合也用不到高并发
8. **接口没有认证鉴权，CORS都是开放的**：没有认证机制分不清是谁访问的，不过这就是个个人使用项目
