# kbAgent

可控的地质灾害行业智能工作流平台。

当前版本：`0.3.0`

开发中：`v0.6.0` 混合检索增强。v0.3–v0.6 均为堆叠开发版本，当前不视为正式发布版本。

## 当前能力

- Vue 3 + TypeScript + Vite + Element Plus 前端骨架
- Spring Boot 3.2 后端骨架
- 统一 API 响应、异常处理与请求 ID
- MySQL、Redis、Milvus、MinIO、RabbitMQ 基础设施编排
- Flyway 数据库迁移
- 前后端健康检查页面
- GitHub Actions 前后端构建
- 知识库创建、查询和删除
- PDF、DOCX 上传、异步解析、切块和向量入库
- 文档处理进度、失败重试和跨存储删除
- 本地确定性 Embedding，以及 OpenAI 兼容 Embedding 配置
- Dense Top 5 RAG、会话与消息持久化、来源引用快照
- 确定性资料不足拒答，以及本地/OpenAI 兼容聊天模型

## 环境要求

- Java 21
- Maven 3.9+
- Node.js 22+
- WSL 2（推荐 Ubuntu 24.04）
- WSL 内安装 Docker Engine 24+ 和 Docker Compose v2

## 启动基础设施

Docker 命令统一在 WSL 内执行。进入 WSL 后：

```bash
cd /mnt/d/科博智能体
cp -n .env.example .env
docker compose up -d
docker compose ps
```

Windows 侧不直接运行 Docker 命令。首次拉取镜像受网络影响时，可重复执行 `docker compose pull`，已下载的层会继续复用。

默认服务端口：

| 服务 | 端口 |
| --- | --- |
| 后端 API | 58081 |
| 前端开发服务器 | 5173 |
| MySQL | 65306 |
| Redis | 65379 |
| RabbitMQ | 5672 / 15672 |
| MinIO | 9000 / 9001 |
| Milvus | 19530 |

## 启动后端

```bash
cd backend
mvn spring-boot:run
```

健康检查：

- `GET http://localhost:58081/api/v1/system/status`
- `GET http://localhost:58081/actuator/health`

知识入库主要接口：

- `POST /api/v1/knowledge-bases`
- `GET /api/v1/knowledge-bases`
- `DELETE /api/v1/knowledge-bases/{id}`
- `POST /api/v1/knowledge-bases/{id}/documents`
- `GET /api/v1/knowledge-bases/{id}/documents`
- `GET /api/v1/documents/{id}`
- `POST /api/v1/documents/{id}/retry`
- `DELETE /api/v1/documents/{id}`
- `POST /api/v1/knowledge-bases/{id}/sessions`
- `GET /api/v1/knowledge-bases/{id}/sessions`
- `GET /api/v1/sessions/{id}`
- `POST /api/v1/sessions/{id}/questions`

v0.4 开发接口：

- `POST /api/v1/sessions/{id}/questions/stream`（SSE）
- `POST /api/v1/messages/{id}/cancel`
- `DELETE /api/v1/sessions/{id}`

## 启动前端

```bash
cd frontend
npm ci
npm run dev
```

访问 `http://localhost:5173`。开发服务器会将 `/api` 和 `/actuator` 转发到后端。

## 验证

```bash
cd backend
mvn verify

cd ../frontend
npm ci
npm run typecheck
npm run build

# v0.3 合成 RAG 资产
cd ..
python evaluation/v0.3/validate_assets.py

# 后端与基础设施运行后，执行完整 30 题端到端评测
python evaluation/v0.3/run_evaluation.py --base-url http://127.0.0.1:58081

# v0.4 SSE 解析器与状态机自检（无需启动后端）
python evaluation/v0.4/sse_contract.py self-test

# 后端运行且已创建会话后执行 SSE 黑盒测试
python evaluation/v0.4/sse_contract.py stream --session-id <SESSION_ID>
python evaluation/v0.4/sse_contract.py disconnect --session-id <SESSION_ID> --client-request-id v04-disconnect-001
python evaluation/v0.4/sse_contract.py cancel --session-id <SESSION_ID> --client-request-id v04-cancel-001
```

## v0.3 RAG 评测

`evaluation/v0.3` 包含两个可公开提交的合成 DOCX 和 30 道评测题，覆盖直接事实、数值阈值、流程、多证据问题和资料外拒答。语料中的地点、数值与流程均为虚构，只用于软件评测，不构成现实防灾依据。

发布质量评测必须使用真实语义 Embedding 与 OpenAI 兼容聊天模型；默认本地 hash Embedding 只证明工程链路和可重复性，不替代语义质量结论。Runner 使用 Dense Top 5，输出逐题结果、Recall@5、拒答率、引用定位率、P50/P95，并记录模型、语料版本和参数。详细契约见 `evaluation/v0.3/README.md`。

v0.3 范围包括同步基础问答、单知识库会话、来源引用、资料不足拒答及评测；SSE、停止生成和复杂多轮体验留给 v0.4，混合检索和 Rerank 留给 v0.6。

## v0.4 流式对话（开发中）

v0.4 使用 `text/event-stream` 返回 `start`、`status`、`delta`、`citations`，以及唯一的 `done`、`cancelled` 或 `error` 终态。所有事件共享 `assistantMessageId`；SSE event id 从 1 连续递增；`GENERATING` 状态先于首个 `delta`。停止生成会取消浏览器连接和服务端模型调用，保留已生成前缀并将消息标记为 `CANCELLED`。

简单多轮只使用同一会话最近的完整成功轮次，超限时从最旧历史开始整轮删除。模型输入/输出 Token、首 Token、总耗时和调用次数随消息持久化；OpenAI 兼容 provider 优先使用其 usage，未返回时使用本地估算值。

Markdown 必须禁用原始 HTML或经过严格清理，危险 URL 不得渲染；引用卡只读取服务端 citation 对象，不能把模型输出的 `[n]` 自动当成真实来源。完整事件表和黑盒测试见 `evaluation/v0.4/README.md`。

v0.4 发布前必须先证明 v0.3 的 CI、30 题 RAG 评测、WSL 真链路、Tag 和 Release 均已完成，然后重跑全部 v0.3 回归以及 v0.4 的流式、停止、断线、恢复、Markdown 安全和上下文裁剪测试。

## v0.5 平台巡检报告 Agent（开发中）

v0.5 提供固定报告 Agent：前端依据 JSON Schema 展示表单，任务经 MySQL Outbox 和 RabbitMQ 异步执行，固定流程完成 Dense RAG 检索、模型分析、DOCX 渲染、结构校验和 MinIO 上传。页面可恢复任务状态、失败原因，并对失败任务按原参数重试；完成结果通过短期预签名地址下载。

任务采用服务端签名的 HttpOnly Cookie 做匿名浏览器会话隔离。它不是用户认证，也不代表知识库、会话和文档已有账号级授权；v0.7 将由 JWT 用户身份接管 Owner 抽象。部署时必须替换 `AGENT_OWNER_COOKIE_SECRET`，HTTPS 环境启用 `AGENT_OWNER_COOKIE_SECURE=true`。

v0.5 已完成本地单元/集成测试和 WSL Docker 真链路验证；由于当前机器缺少 LibreOffice，DOCX 已完成 Apache POI 重新打开、必需内容与页面节属性检查，但尚未完成 PNG 视觉渲染门禁。v0.3、v0.4 正式发布前，v0.5 不得合并、打 Tag 或创建 Release。

## v0.6 混合检索（开发中）

默认检索链为：查询术语扩展 → Dense 与 Milvus 原生 BM25 Sparse 并行召回 → RRF 融合 → 本地词项重叠 Rerank → 同文档当前版本相邻块扩展 → 去重与 Token 预算裁剪。Sparse 使用独立的 `<dense collection>_bm25` collection；为兼容 Milvus 2.5.4，中文与编号先稳定分词再由内置 BM25 函数建立 Sparse 索引。`RAG_RETRIEVAL_MODE=dense-only` 可恢复 v0.3 Dense 路径；Dense、Sparse 或 Rerank 单点失败时按可用通道降级，两路召回同时失败才返回服务故障。

正式发布必须使用 `evaluation/v0.6/compare_runs.py` 与真实语义模型的 v0.3 Dense 基线成对评测。当前 30 题合成集只用于固定回归，其中编号题仅一题，不能据此宣称真实规范编号或真实地灾资料泛化能力。

## 配置安全

- 真实配置只写入本地 `.env`，不要提交到 Git。
- 仓库只保存无敏感值的 `.env.example`。
- 上传文件、日志、生成报告和模型文件默认被 `.gitignore` 排除。

## 版本流程

功能通过短分支和 Pull Request 合并到 `main`。每个通过验收的次版本都会创建不可变 Git Tag 和 GitHub Release。

## v0.3 回退

应用回退时部署已验证的 `v0.2.0` Tag。数据库必须通过配套迁移回退或从备份恢复，禁止手工删除表后不留记录。若更换 Embedding 模型或维度，应新建或完整重建 Milvus collection，不能混用不同维度或不同模型生成的向量；回退到 v0.2.0 前应保留 v0.3 会话数据备份，并恢复 v0.2 对应的 collection 与配置。

## v0.4 回退（开发预案）

v0.4 只能回退到已经验收并发布的 `v0.3.0` Tag。回退前停止新的流式请求，等待或取消所有进行中的生成，备份新增的消息 usage、耗时和取消状态，再按正式 V4 数据库迁移的回退方案恢复 V3 schema。v0.3 客户端应能忽略新增响应字段；不得只部署旧后端却保留不兼容的 V4 数据结构。由于 v0.3 尚未完成发布门禁，本预案当前不能作为正式生产回退证明。
