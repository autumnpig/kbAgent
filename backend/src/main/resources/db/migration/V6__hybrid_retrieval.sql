CREATE INDEX idx_chunk_document_sequence ON document_chunk (document_id, processing_version, chunk_index);
UPDATE app_metadata SET metadata_value = '0.6.0' WHERE metadata_key = 'schema_version';
