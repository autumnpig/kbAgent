ALTER TABLE chat_message ADD COLUMN prompt_tokens INT NOT NULL DEFAULT 0;
ALTER TABLE chat_message ADD COLUMN completion_tokens INT NOT NULL DEFAULT 0;
ALTER TABLE chat_message ADD COLUMN total_duration_ms BIGINT NOT NULL DEFAULT 0;
ALTER TABLE chat_message ADD COLUMN first_token_duration_ms BIGINT NULL;
ALTER TABLE chat_message ADD COLUMN model_attempts INT NOT NULL DEFAULT 0;

UPDATE app_metadata SET metadata_value = '0.4.0' WHERE metadata_key = 'schema_version';
