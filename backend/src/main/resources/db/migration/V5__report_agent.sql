CREATE TABLE agent_task (
    id CHAR(36) PRIMARY KEY,
    owner_id VARCHAR(100) NOT NULL,
    agent_type VARCHAR(64) NOT NULL,
    knowledge_base_id CHAR(36) NOT NULL,
    client_request_id VARCHAR(100) NULL,
    input_json MEDIUMTEXT NOT NULL,
    status VARCHAR(24) NOT NULL,
    progress INT NOT NULL DEFAULT 0,
    stage VARCHAR(64) NOT NULL,
    run_version INT NOT NULL DEFAULT 1,
    model VARCHAR(120) NOT NULL,
    prompt_version VARCHAR(120) NOT NULL,
    knowledge_base_version VARCHAR(100) NOT NULL,
    result_object_key VARCHAR(700) NULL,
    result_file_name VARCHAR(255) NULL,
    error_message VARCHAR(2000) NULL,
    retry_of_task_id CHAR(36) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    started_at TIMESTAMP(6) NULL,
    completed_at TIMESTAMP(6) NULL,
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_agent_task_kb FOREIGN KEY (knowledge_base_id) REFERENCES knowledge_base(id),
    CONSTRAINT fk_agent_task_retry FOREIGN KEY (retry_of_task_id) REFERENCES agent_task(id),
    CONSTRAINT uk_agent_task_request UNIQUE (owner_id, client_request_id),
    INDEX idx_agent_task_owner (owner_id, created_at),
    INDEX idx_agent_task_status (status, updated_at)
);

CREATE TABLE agent_task_job (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_id CHAR(36) NOT NULL,
    run_version INT NOT NULL,
    status VARCHAR(24) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    last_error VARCHAR(2000) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_agent_job_task FOREIGN KEY (task_id) REFERENCES agent_task(id) ON DELETE CASCADE,
    CONSTRAINT uk_agent_job_version UNIQUE (task_id, run_version),
    INDEX idx_agent_job_dispatch (status, next_attempt_at)
);

UPDATE app_metadata SET metadata_value = '0.5.0' WHERE metadata_key = 'schema_version';
