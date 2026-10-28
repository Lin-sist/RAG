CREATE TABLE document_text_snapshot (
    tenant_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    text_sha256 VARCHAR(64) NOT NULL,
    text_length INT NOT NULL,
    format_version INT NOT NULL DEFAULT 1,
    content LONGTEXT NOT NULL,
    PRIMARY KEY (tenant_id, document_id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE TABLE document_text_page (
    tenant_id BIGINT NOT NULL,
    document_id BIGINT NOT NULL,
    start_pos INT NOT NULL,
    end_pos INT NOT NULL,
    content TEXT NOT NULL,
    PRIMARY KEY (tenant_id, document_id, start_pos)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
