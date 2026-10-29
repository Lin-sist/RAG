package com.enterprise.rag.admin.kb.service;

import com.enterprise.rag.admin.kb.entity.DocumentTextSnapshot;
import com.enterprise.rag.admin.kb.mapper.DocumentMapper;
import com.enterprise.rag.admin.kb.mapper.DocumentTextSnapshotMapper;
import com.enterprise.rag.admin.kb.mapper.IndexTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class DocumentTextSnapshotService {
    public static final int MAX_BYTES = 8 * 1024 * 1024;
    private final DocumentMapper documents;
    private final IndexTaskMapper tasks;
    private final DocumentTextSnapshotMapper snapshots;

    /** Called through a separate Spring bean; failures are isolated by the ingest caller. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void capture(long tenantId, String taskId, long kbId, long documentId, String hash, String text) {
        capture(tenantId, taskId, kbId, documentId, hash, text, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void capture(long tenantId, String taskId, long kbId, long documentId, String hash, String text, String markdown) {
        if (text == null || text.isBlank() || text.length() > MAX_BYTES
                || text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) return;
        // Match the existing finalizer's task -> document lock order. Delete only locks document.
        var task = tasks.lockByTenantAndTaskIdForUpdate(tenantId, taskId);
        var doc = documents.lockByTenantAndIdForUpdate(tenantId, documentId);
        if (task == null || doc == null || !Objects.equals(task.getDocumentId(), documentId)
                || !Objects.equals(task.getTenantId(), tenantId) || !Objects.equals(doc.getTenantId(), tenantId)
                || !Objects.equals(task.getOwnerId(), doc.getUploaderId()) || !Objects.equals(doc.getKbId(), kbId)
                || !"COMPLETED".equals(doc.getStatus()) || !Objects.equals(hash, doc.getContentHash())
                || (task.getPreparedContentHash() != null && !Objects.equals(hash, task.getPreparedContentHash()))) return;
        int format = 1;
        if (markdown != null && com.enterprise.rag.document.parser.MarkdownReadingSource.supports(doc.getFileType())
                && !markdown.isBlank() && markdown.length() <= MAX_BYTES && markdown.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES
                && hash.equals(sha256(com.enterprise.rag.document.parser.MarkdownReadingSource.project(markdown).text()))) {
            text = markdown; format = 2;
        }
        String sha = sha256(text);
        var old = snapshots.metadata(tenantId, documentId);
        if (old != null && Integer.valueOf(2).equals(old.getFormatVersion()) && format == 1) return;
        if (old != null && Objects.equals(hash, old.getContentHash()) && sha.equals(old.getTextSha256())) return;
        snapshots.deletePages(tenantId, documentId);
        if (old != null) snapshots.delete(tenantId, documentId);
        var snapshot = new DocumentTextSnapshot();
        snapshot.setTenantId(tenantId); snapshot.setDocumentId(documentId); snapshot.setContentHash(hash);
        snapshot.setTextSha256(sha); snapshot.setTextLength(text.length()); snapshot.setFormatVersion(format);
        snapshot.setContent(text); snapshots.insert(snapshot);
        for (var page : pages(text, format)) snapshots.insertPage(tenantId, documentId, page);
    }

    public static java.util.List<DocumentTextSnapshotMapper.Page> pages(String text, int format) {
        if (format == 2) return com.enterprise.rag.document.parser.MarkdownReadingSource.pages(text, DocumentReaderService.PAGE_CHARS).stream()
                .map(p -> new DocumentTextSnapshotMapper.Page(p.start(), p.end(), text.substring(p.start(), p.end()))).toList();
        var pages = new java.util.ArrayList<DocumentTextSnapshotMapper.Page>();
        for (int start = 0; start < text.length();) {
            int end = Math.min(text.length(), start + DocumentReaderService.PAGE_CHARS);
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1)) && Character.isLowSurrogate(text.charAt(end))) end--;
            pages.add(new DocumentTextSnapshotMapper.Page(start, end, text.substring(start, end)));
            start = end;
        }
        return pages;
    }

    public static String sha256(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA256_UNAVAILABLE", e); }
    }
}
