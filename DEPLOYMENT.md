# Deployment Guide

本文档用于从零搭建并部署 `vector-repository` 后端服务。

## 1. 目标环境

建议环境：

- Windows 10/11 或 Linux
- Java 17
- Maven 3.9+
- 可用的 OpenAI 兼容聊天模型服务
- 可选：Ollama，本地 embedding 使用

会话、历史、摘要、聊天记忆和向量数据统一存放在 SQLite 文件中，不需要额外部署 Redis 或 Elasticsearch。

## 2. 获取项目

```powershell
git clone <your-repository-url>
cd vector-repository
```

## 3. 准备基础依赖

### SQLite

SQLite 无需单独安装数据库服务，由 `sqlite-jdbc` 直接读写本地文件。默认通过 p6spy 驱动连接，便于在控制台查看完整 SQL：

```yaml
spring:
  datasource:
    driver-class-name: com.p6spy.engine.spy.P6SpyDriver
    url: "jdbc:p6spy:sqlite:./data/vector-repository.db?busy_timeout=5000&journal_mode=WAL&foreign_keys=on"
```

p6spy 的输出格式由 `src/main/resources/spy.properties` 控制，默认把带参数的 SQL 打印到控制台。
如果不需要 SQL 日志，可以把驱动改回 `org.sqlite.JDBC`，并去掉 URL 中的 `p6spy:` 前缀。

项目启动时会自动创建 `data/` 目录，并执行 `src/main/resources/schema.sql`。
脚本使用 `CREATE TABLE IF NOT EXISTS`，已存在的表不会被重复创建，缺失的表会自动补齐；
但它不会修改已有表的列结构。如果从旧版本升级且表结构有变更（例如移除冗余列、`kb_vector` 新增 `heading_path`），
需要删除旧数据库文件重新生成，或手动执行对应的迁移 SQL。

如果希望把数据库放到其他位置，直接修改 `application.yaml` 中的 `spring.datasource.url`，
保留 `jdbc:p6spy:sqlite:` 前缀即可，例如：

```yaml
spring:
  datasource:
    url: "jdbc:p6spy:sqlite:D:/data/vector-repository.db?busy_timeout=5000&journal_mode=WAL&foreign_keys=on"
```

### 聊天模型 API

编辑或覆盖 `src/main/resources/application-api.yaml` 中的占位项，推荐使用环境变量：
当前项目目录没有提交的 `application-api.yaml` 请先自行创建到 `src/main/resources/` 目录下。

```yaml
spring:
  ai:
    model:
      chat: openai
      embedding: openai

    openai:
      # OpenAI 兼容服务地址，例如阿里云百炼、硅基流动、自建兼容网关等
      base-url: ${OPENAI_BASE_URL:https://your-openai-compatible-base-url}
      # 请通过环境变量或本地私有配置覆盖，禁止提交真实密钥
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

```powershell
$env:OPENAI_BASE_URL="https://your-openai-compatible-base-url"
$env:OPENAI_API_KEY="your-api-key"
$env:OPENAI_CHAT_MODEL="your-chat-model"
$env:SILICONFLOW_BASE_URL="https://api.siliconflow.cn"
$env:SILICONFLOW_API_KEY="your-siliconflow-api-key"
$env:SILICONFLOW_EMBEDDING_MODEL="BAAI/bge-m3"
$env:OLLAMA_BASE_URL="http://127.0.0.1:11434"
$env:OLLAMA_EMBEDDING_MODEL="qwen3-embedding:0.6b"
```

### Ollama（可选）

如果 embedding 走本地 Ollama，先安装并启动 Ollama，然后拉取模型：

```powershell
ollama pull qwen3-embedding:0.6b
ollama list
ollama ps
```
### 或者直接添加在 `application-api.yaml` 中配置

### LM Studio（本地测试）

如果需要完全离线测试，用 LM Studio 同时提供聊天和 embedding 服务：

1. 在 LM Studio 中设置模型目录（例如 `E:\xiang_E\LM-models`），下载并加载模型
2. 启动 Local Server，默认地址 `http://localhost:1234`
3. 用 `lmstudio` profile 启动：

```powershell
mvn spring-boot:run -Dspring-boot.run.profiles=lmstudio
```

`application-lmstudio.yaml` 默认聊天模型为 `openai/gpt-oss-20b`，embedding 模型为
`text-embedding-qwen3-embedding-0.6b`（1024 维）。模型 ID 以 LM Studio 的
`GET http://localhost:1234/v1/models` 返回结果为准。

注意：Spring AI 会自动拼接 `/v1/chat/completions`、`/v1/embeddings`，
因此 `LMSTUDIO_BASE_URL` 只写到 `http://localhost:1234`，不要带 `/v1`。


## 4. 检查提示词配置

当前聊天、摘要、摘要再压缩提示词在 `src/main/resources/application-prompt.yaml` 中配置。

至少要保证这几个键存在：

- `app.chat.chat-system-prompt`
- `app.summary.summary-system-prompt`
- `app.merge.summary-merge-prompt`

如果缺失，聊天摘要链路会在运行时报配置异常。

## 5. 检查上传文件限制

默认配置：

```yaml
spring:
  servlet:
    multipart:
      max-file-size: 10MB
      max-request-size: 10MB
```

如果要放宽限制，请修改 `application-fileupload.yaml`。

## 6. 本地启动

### 方式一：直接运行

```powershell
mvn spring-boot:run
```

### 方式二：打包后运行

```powershell
mvn clean package
java -jar target/vector-repository-0.0.1-SNAPSHOT.jar
```

## 7. 启动后检查项

### 基础检查

- 端口是否成功监听：默认 `8080`
- 日志中是否出现 Spring Boot 启动完成信息
- `data/vector-repository.db` 是否已创建，`chat_session`、`chat_history`、`chat_summary`、`SPRING_AI_CHAT_MEMORY`、`knowledge_base`、`kb_upload_task`、`kb_vector` 等表是否存在
- 聊天模型 API 是否可连通

### 功能检查建议

1. 创建会话
2. 发起一次普通流式聊天
3. 测试停止对话
4. 上传一份知识库文档
5. 测试启用知识库后的聊天
6. 测试会话历史查询
7. 测试回滚最后一轮
8. 测试多轮对话后摘要压缩是否触发

## 8. 生产部署建议

### 配置管理

- 不要把真实密钥写进仓库
- 生产环境优先用环境变量、配置中心或外部挂载配置
- 建议将 `application-api.yaml` 保持为占位模板

### 进程管理

可以用以下任一方式管理进程：

- Windows 服务
- NSSM
- systemd
- Docker
- Kubernetes

### 日志与目录

建议关注这些目录：

- `data/`：SQLite 数据库文件，注意备份，不要随意删除
- `logs/`
- `.runtime/`
- `target/`

建议把运行时临时目录和日志目录都加入清理策略；`data/` 目录应纳入备份策略。

### 资源建议

- SQLite：单文件数据库，建议放在本地磁盘而不是网络文件系统；同一时刻只允许一个写事务，连接池已限制为较小的值
- Ollama：若本地 embedding 模型较慢，优先评估是否改成远程 embedding API

## 9. 常见问题

### 聊天接口返回系统异常

优先检查：

- 上游聊天模型是否可访问
- API Key 是否正确
- 请求是否被手动停止后又被误判为异常

### 上传文档失败

优先检查：

- 文件大小是否超限
- `data/` 目录是否可写、磁盘空间是否充足
- embedding 模型是否正常响应
- 上传任务是否卡在异步处理阶段
- `knowledge_base` 表中对应记录的状态是否为 `failed`（失败后允许重新上传）

### 项目无法关闭或重启卡住

优先检查：

- 是否仍有未结束的流式请求
- 是否有异步线程未释放
- 外部模型调用是否长时间阻塞

## 10. 后续可扩展方向

- 接入配置中心统一管理模型配置
- 把摘要链路做成可观测任务
- 为知识库上传增加进度查询和失败重试
- 为聊天链路增加监控指标和追踪
