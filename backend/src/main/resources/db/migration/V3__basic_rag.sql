CREATE TABLE chat_session (
    id CHAR(36) PRIMARY KEY,
    knowledge_base_id CHAR(36) NOT NULL,
    title VARCHAR(120) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_chat_session_knowledge_base FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_base(id),
    INDEX idx_chat_session_updated (updated_at)
);

CREATE TABLE chat_message (
    id CHAR(36) PRIMARY KEY,
    session_id CHAR(36) NOT NULL,
    role VARCHAR(16) NOT NULL,
    content MEDIUMTEXT NOT NULL,
    client_request_id VARCHAR(100) NULL,
    reply_to_message_id CHAR(36) NULL,
    status VARCHAR(16) NOT NULL,
    refused BOOLEAN NOT NULL DEFAULT FALSE,
    model VARCHAR(120) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_chat_message_session FOREIGN KEY (session_id) REFERENCES chat_session(id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_message_reply FOREIGN KEY (reply_to_message_id) REFERENCES chat_message(id) ON DELETE CASCADE,
    INDEX idx_chat_message_session (session_id, created_at)
);

CREATE UNIQUE INDEX uk_chat_message_client_request
    ON chat_message (session_id, client_request_id);
CREATE UNIQUE INDEX uk_chat_message_reply
    ON chat_message (reply_to_message_id);

CREATE TABLE chat_citation (
    id CHAR(36) PRIMARY KEY,
    message_id CHAR(36) NOT NULL,
    ordinal_no INT NOT NULL,
    source_type VARCHAR(24) NOT NULL,
    document_id CHAR(36) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    page_number INT NULL,
    chunk_id CHAR(36) NOT NULL,
    chunk_index INT NOT NULL,
    content_snapshot MEDIUMTEXT NOT NULL,
    relevance_score DOUBLE NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_chat_citation_message FOREIGN KEY (message_id) REFERENCES chat_message(id) ON DELETE CASCADE,
    CONSTRAINT uk_chat_citation_ordinal UNIQUE (message_id, ordinal_no),
    INDEX idx_chat_citation_document (document_id)
);

UPDATE app_metadata SET metadata_value = '0.3.0' WHERE metadata_key = 'schema_version';
