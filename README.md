# kbAgent

可控的地质灾害行业智能工作流平台。

当前版本：`0.1.0-SNAPSHOT`

## v0.1.0 能力

- Vue 3 + TypeScript + Vite + Element Plus 前端骨架
- Spring Boot 3.2 后端骨架
- 统一 API 响应、异常处理与请求 ID
- MySQL、Redis、Milvus、MinIO、RabbitMQ 基础设施编排
- Flyway 数据库迁移
- 前后端健康检查页面
- GitHub Actions 前后端构建

## 环境要求

- Java 21
- Maven 3.9+
- Node.js 22+
- Docker 24+
- Docker Compose v2

## 启动基础设施

```bash
copy .env.example .env
docker compose up -d
docker compose ps
```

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
```

## 配置安全

- 真实配置只写入本地 `.env`，不要提交到 Git。
- 仓库只保存无敏感值的 `.env.example`。
- 上传文件、日志、生成报告和模型文件默认被 `.gitignore` 排除。

## 版本流程

功能通过短分支和 Pull Request 合并到 `main`。每个通过验收的次版本都会创建不可变 Git Tag 和 GitHub Release。
