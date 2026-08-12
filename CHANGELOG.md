# Changelog

## [0.6.0] - Unreleased

- 新增 Dense 与 Milvus 原生 BM25 Sparse 并行召回、RRF 融合及 Dense-only 回归开关。
- 新增可降级 Rerank、地灾同义词、相邻块扩展、去重和 Token 预算裁剪。
- 新增混合检索诊断与 v0.3/v0.6 成对语义评测门禁。
- v0.6 为堆叠开发版本，尚未通过真实语义模型对比评测，不得发布。

## [0.5.0] - Unreleased

- 新增固定平台巡检报告 Agent、JSON Schema 表单与异步任务状态。
- 新增 MySQL Outbox、RabbitMQ 幂等消费、Dense RAG/模型分析和 DOCX/MinIO 结果链路。
- 新增签名 HttpOnly 匿名 Owner Cookie、失败重试和短期下载链接。
- v0.5 为堆叠开发版本；等待 v0.3/v0.4 发布门禁及 DOCX 视觉渲染验收。

All notable changes to kbAgent are documented in this file.

The project follows Semantic Versioning while it is in the `0.x` Demo phase.

## [Unreleased]

### Added

- Documented the in-development v0.4 SSE event contract, streaming configuration, context budgets, cancellation, testing, and rollback prerequisites.
- Added a dependency-free SSE contract checker with self-test, live stream, intentional disconnect, cancellation, and session-recovery modes.

### Changed

- Clarified that v0.4 is stacked on v0.3 and cannot be released until the independent v0.3 CI, evaluation, integration, tag, and release gates pass.

## [0.3.0] - 2026-08-12

### Added

- Added two public synthetic DOCX fixtures and a 30-question v0.3 RAG evaluation set.
- Added a machine-readable evaluation schema, corpus manifest, SHA-256 validation, and reproducible DOCX generator.
- Documented v0.3 chat-model and Dense Top-5 configuration, evaluation gates, scope, and rollback guidance.
- Added persistent chat sessions, synchronous Dense RAG, source snapshots, deterministic refusal, and idempotent questions.
- Added an OpenAI-compatible chat adapter with timeout, rate-limit, unavailable, and invalid-response error mapping.
- Added a non-streaming chat UI with history recovery and citation cards.
- Added a repeatable API-driven 30-question evaluation runner.

### Security

- Evaluation fixtures use fictional places, thresholds, and procedures and contain no private user documents.

## [0.2.0] - 2026-08-12

### Added

- Knowledge base create, list, and delete APIs.
- Asynchronous PDF and DOCX ingestion through MinIO, RabbitMQ, Tika, and Milvus.
- Idempotent processing jobs, progress reporting, retries, and coordinated deletion.
- Knowledge base and document management UI.

### Fixed

- Added the required VarChar primary-key length when creating the Milvus collection.
- Prevented duplicate failed messages from reprocessing an unchanged document version.
- Prevented deletion while a document is actively processing.
- Allowed both localhost loopback origins in the local development UI.
- Returned a structured 400 response for malformed JSON requests.

### Verified

- Real DOCX ingestion completed with 25 chunks after a versioned retry.
- Real PDF ingestion completed with 50 page-aware chunks across pages 1-14.
- Duplicate RabbitMQ delivery left MySQL and Milvus counts unchanged.
- Coordinated deletion removed MySQL rows, Milvus vectors, MinIO objects, and Redis progress.

## [0.1.0] - 2026-08-11

### Added

- Initial Vue and Spring Boot application skeletons.
- Docker Compose infrastructure for MySQL, Redis, RabbitMQ, MinIO, and Milvus.
- Health endpoints, database migration, and continuous integration.
