# Changelog

All notable changes to kbAgent are documented in this file.

The project follows Semantic Versioning while it is in the `0.x` Demo phase.

## [Unreleased]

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
