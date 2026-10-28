package com.enterprise.rag.admin.kb.entity;

import lombok.Data;

/** Internal parsed-text storage; never returned as an API entity. */
@Data
public class DocumentTextSnapshot {
    private Long tenantId;
    private Long documentId;
    private String contentHash;
    private String textSha256;
    private Integer textLength;
    private Integer formatVersion;
    private String content;
}
