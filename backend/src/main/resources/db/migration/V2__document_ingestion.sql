CREATE TABLE knowledge_base (
    id CHAR(36) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_knowledge_base_name UNIQUE (name)
);

CREATE TABLE kb_document (
    id CHAR(36) PRIMARY KEY,
    knowledge_base_id CHAR(36) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL,
    object_key VARCHAR(700) NOT NULL,
    status VARCHAR(32) NOT NULL,
    processing_version INT NOT NULL DEFAULT 1,
    progress INT NOT NULL DEFAULT 0,
    chunk_count INT NOT NULL DEFAULT 0,
    error_message VARCHAR(2000) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_document_knowledge_base FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_base(id),
    CONSTRAINT uk_document_object_key UNIQUE (object_key),
    INDEX idx_document_knowledge_base (knowledge_base_id, created_at),
    INDEX idx_document_status (status, updated_at)
);

CREATE TABLE document_chunk (
    id CHAR(36) PRIMARY KEY,
    document_id CHAR(36) NOT NULL,
    processing_version INT NOT NULL,
    chunk_index INT NOT NULL,
    page_number INT NULL,
    content MEDIUMTEXT NOT NULL,
    token_count INT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_chunk_document FOREIGN KEY (document_id) REFERENCES kb_document(id) ON DELETE CASCADE,
    CONSTRAINT uk_document_chunk_version UNIQUE (document_id, processing_version, chunk_index),
    INDEX idx_chunk_document (document_id, processing_version)
);

CREATE TABLE document_job (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    document_id CHAR(36) NOT NULL,
    processing_version INT NOT NULL,
    status VARCHAR(24) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    last_error VARCHAR(2000) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_job_document FOREIGN KEY (document_id) REFERENCES kb_document(id) ON DELETE CASCADE,
    CONSTRAINT uk_document_job_version UNIQUE (document_id, processing_version),
    INDEX idx_job_dispatch (status, next_attempt_at)
);

UPDATE app_metadata SET metadata_value = '0.2.0' WHERE metadata_key = 'schema_version';
