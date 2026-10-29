package com.enterprise.rag.admin.kb.service;

import com.enterprise.rag.admin.kb.entity.Document;
import com.enterprise.rag.admin.kb.entity.DocumentChunk;
import com.enterprise.rag.admin.kb.entity.DocumentTextSnapshot;
import com.enterprise.rag.admin.kb.mapper.DocumentMapper;
import com.enterprise.rag.admin.kb.mapper.DocumentChunkMapper;
import com.enterprise.rag.admin.kb.mapper.DocumentTextSnapshotMapper;
import com.enterprise.rag.admin.security.AuthorizationService;
import com.enterprise.rag.admin.security.RequestIdentity;
import com.enterprise.rag.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class DocumentReaderService {
    public static final int PAGE_CHARS = 16_384, CHUNK_BYTES = 256 * 1024;
    private static final int CATALOG_PAGE_LIMIT = 10_000, READER_CHUNKS_PER_PAGE = 20;
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON_BOUNDS = new com.fasterxml.jackson.databind.ObjectMapper();
    private final AuthorizationService authorization;
    private final DocumentMapper documents;
    private final DocumentChunkMapper chunks;
    private final DocumentTextSnapshotMapper snapshots;
    public record Info(long documentId, String title, String fileType, String status, String mode,
            String version, Integer totalChars, int chunkCount, String reason, List<Integer> pageCursors,
            String textFormat, List<Integer> markdownFallbackCursors) {}
    public record TextPage(String version, int start, int end, String text, int totalChars, Integer nextCursor) {}
    public record Chunk(String chunkId, int chunkIndex, String content, String reason) {}
    public record ChunkPage(List<Chunk> chunks, Integer nextAfterIndex) {}
    public record Focus(Chunk chunk, String location, Integer start, Integer end, Integer cursor, String version) {}

    public Info info(RequestIdentity who, long kbId, long docId) {
        Document doc = requireDocument(who, kbId, docId);
        if (!"COMPLETED".equals(doc.getStatus())) return new Info(docId, doc.getTitle(), doc.getFileType(), doc.getStatus(),
                "UNAVAILABLE", null, null, 0, "DOCUMENT_NOT_READY", List.of(), "PLAIN_TEXT", List.of());
        var snapshot = snapshot(who, doc);
        List<Integer> cursors;
        int count;
        if (snapshot != null) {
            cursors = snapshots.pageCursors(who.tenantId(), docId, snapshot.getTextSha256(), CATALOG_PAGE_LIMIT + 1);
            if (cursors.size() > CATALOG_PAGE_LIMIT) throw catalogTooLarge();
            count = chunks.countActiveByTenantAndDocumentId(who.tenantId(), docId);
        } else {
            var catalog = chunkPageCatalog(who.tenantId(), docId);
            cursors = catalog.cursors(); count = catalog.chunkCount();
        }
        boolean markdown = snapshot != null && Integer.valueOf(2).equals(snapshot.getFormatVersion());
        var fallbacks = markdown ? com.enterprise.rag.document.parser.MarkdownReadingSource.pages(
                requireSnapshotContent(who.tenantId(), docId, snapshot.getTextSha256()), PAGE_CHARS).stream()
                .filter(p -> !p.renderable()).map(com.enterprise.rag.document.parser.MarkdownReadingSource.Page::start).toList() : List.<Integer>of();
        return new Info(docId, doc.getTitle(), doc.getFileType(), doc.getStatus(),
                snapshot != null ? "PARSED_TEXT" : count > 0 ? "INDEXED_CHUNKS" : "UNAVAILABLE",
                snapshot == null ? null : snapshot.getTextSha256(), snapshot == null ? null : snapshot.getTextLength(), count,
                snapshot != null ? null : count > 0 ? "FULL_TEXT_UNAVAILABLE" : "CONTENT_UNAVAILABLE", List.copyOf(cursors),
                markdown ? "MARKDOWN" : "PLAIN_TEXT", fallbacks);
    }

    private record ChunkCatalog(List<Integer> cursors, int chunkCount) {}

    /** Build only navigation integers; keep row batches bounded and mirror chunks()'s byte budget. */
    private ChunkCatalog chunkPageCatalog(long tenantId, long docId) {
        var cursors = new ArrayList<Integer>();
        int after = -1, count = 0, pageCount = 0, pageBytes = 0;
        while (true) {
            var rows = chunks.readerPage(tenantId, docId, after, 50);
            if (rows.isEmpty()) break;
            for (var row : rows) {
                if (row.getChunkIndex() == null || row.getChunkIndex() <= after) throw failure(
                        "READER_CATALOG_INVALID", "文档分块顺序需要核对，暂不能计算页码", HttpStatus.CONFLICT);
                int size = jsonSize(bounded(row));
                if (count == 0 || pageCount == READER_CHUNKS_PER_PAGE || pageBytes + size > CHUNK_BYTES - 4096) {
                    if (cursors.size() == CATALOG_PAGE_LIMIT) throw catalogTooLarge();
                    cursors.add(after); pageCount = 0; pageBytes = 0;
                }
                pageBytes += size; pageCount++; count++; after = row.getChunkIndex();
            }
            if (rows.size() < 50) break;
        }
        return new ChunkCatalog(cursors, count);
    }

    private BusinessException catalogTooLarge() {
        return failure("READER_CATALOG_TOO_LARGE", "文档超过阅读页目录上限，暂不能生成完整页码", HttpStatus.CONFLICT);
    }

    public TextPage text(RequestIdentity who, long kbId, long docId, String version, int cursor) {
        var doc = requireReady(who, kbId, docId);
        var snapshot = snapshot(who, doc);
        if (snapshot == null) throw failure("READER_TEXT_UNAVAILABLE", "此文档未保存完整解析正文", HttpStatus.CONFLICT);
        if (!Objects.equals(version, snapshot.getTextSha256())) throw failure("READER_VERSION_CHANGED", "正文版本已变化，请重新打开文档", HttpStatus.CONFLICT);
        if (cursor < 0 || cursor >= snapshot.getTextLength()) throw invalid();
        var page = snapshots.page(who.tenantId(), docId, version, cursor);
        if (page == null) throw invalid();
        return new TextPage(version, page.startPos(), page.endPos(), page.content(), snapshot.getTextLength(),
                page.endPos() < snapshot.getTextLength() ? page.endPos() : null);
    }

    public ChunkPage chunks(RequestIdentity who, long kbId, long docId, int afterIndex, int limit) {
        requireReady(who, kbId, docId);
        if (afterIndex < -1 || limit < 1 || limit > 50) throw invalid();
        var rows = chunks.readerPage(who.tenantId(), docId, afterIndex, limit + 1);
        if (afterIndex >= 0 && rows.isEmpty()) throw invalid();
        var result = new ArrayList<Chunk>();
        int bytes = 0, consumed = 0;
        for (var row : rows) {
            if (consumed == limit) break;
            var value = bounded(row);
            int size = jsonSize(value);
            if (!result.isEmpty() && bytes + size > CHUNK_BYTES - 4096) break;
            result.add(value); bytes += size; consumed++;
        }
        Integer next = rows.size() > consumed && !result.isEmpty() ? result.get(result.size() - 1).chunkIndex() : null;
        return new ChunkPage(result, next);
    }

    public Focus focus(RequestIdentity who, long kbId, long docId, String chunkId) {
        var doc = requireReady(who, kbId, docId);
        if (chunkId == null || chunkId.isBlank() || chunkId.length() > 256) throw invalid();
        var row = chunks.selectByTenantAndDocumentIdAndVectorId(who.tenantId(), docId, chunkId);
        if (row == null || !Objects.equals(row.getTenantId(), who.tenantId()) || !Objects.equals(row.getDocumentId(), docId)
                || !chunkId.equals(row.getVectorId()) || row.getChunkIndex() == null || row.getChunkIndex() < 0) throw missing();
        var chunk = bounded(row);
        var snapshot = snapshot(who, doc);
        if (snapshot == null || chunk.content() == null) return new Focus(chunk, "CHUNK_ONLY", null, null, null, null);
        var text = requireSnapshotContent(who.tenantId(), docId, snapshot.getTextSha256());
        DocumentTextLocator.Range range;
        if (Integer.valueOf(2).equals(snapshot.getFormatVersion())) {
            var projected = com.enterprise.rag.document.parser.MarkdownReadingSource.project(text);
            var plainRange = Objects.equals(DocumentTextSnapshotService.sha256(projected.text()), doc.getContentHash())
                    ? DocumentTextLocator.locate(projected.text(), chunk.content(), row.getStartPos(), row.getEndPos()) : null;
            var sourceRange = plainRange == null ? null : projected.range(plainRange.start(), plainRange.end());
            range = sourceRange == null ? null : new DocumentTextLocator.Range(sourceRange.start(), sourceRange.end());
        } else range = DocumentTextLocator.locate(text, chunk.content(), row.getStartPos(), row.getEndPos());
        if (range == null) return new Focus(chunk, "CHUNK_ONLY", null, null, null, snapshot.getTextSha256());
        Integer cursor = snapshots.pageStart(who.tenantId(), docId, range.start());
        return cursor == null ? new Focus(chunk, "CHUNK_ONLY", null, null, null, snapshot.getTextSha256())
                : new Focus(chunk, "EXACT", range.start(), range.end(), cursor, snapshot.getTextSha256());
    }

    private Chunk bounded(DocumentChunk row) {
        String content = row.getContent();
        boolean tooLarge = content != null && (content.length() > CHUNK_BYTES || content.getBytes(StandardCharsets.UTF_8).length > CHUNK_BYTES
                || jsonSize(new Chunk(row.getVectorId(), row.getChunkIndex(), content, null)) > CHUNK_BYTES - 4096);
        return new Chunk(row.getVectorId(), row.getChunkIndex(), tooLarge ? null : content, tooLarge ? "CHUNK_TOO_LARGE" : null);
    }
    private int jsonSize(Chunk chunk) {
        try { return JSON_BOUNDS.writeValueAsBytes(chunk).length + 1; }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException("READER_SERIALIZATION_FAILED", e); }
    }
    private DocumentTextSnapshot snapshot(RequestIdentity who, Document doc) {
        var value = snapshots.metadata(who.tenantId(), doc.getId());
        return value != null && Objects.equals(value.getContentHash(), doc.getContentHash())
                && (Integer.valueOf(1).equals(value.getFormatVersion()) || Integer.valueOf(2).equals(value.getFormatVersion())) ? value : null;
    }
    private String requireSnapshotContent(long tenantId, long docId, String version) {
        String text = snapshots.content(tenantId, docId, version);
        if (text == null) throw failure("READER_VERSION_CHANGED", "正文版本已变化，请重新打开文档", HttpStatus.CONFLICT);
        return text;
    }
    private Document requireReady(RequestIdentity who, long kbId, long docId) {
        var doc = requireDocument(who, kbId, docId);
        if (!"COMPLETED".equals(doc.getStatus())) throw failure("READER_NOT_READY", "文档尚未完成索引，暂不能阅读", HttpStatus.CONFLICT);
        return doc;
    }
    private Document requireDocument(RequestIdentity who, long kbId, long docId) {
        if (kbId <= 0 || docId <= 0) throw invalid();
        authorization.requireKnowledgeBaseReadAccess(kbId, who);
        var doc = documents.selectByTenantAndId(who.tenantId(), docId);
        if (doc == null || !Objects.equals(doc.getTenantId(), who.tenantId()) || !Objects.equals(doc.getKbId(), kbId)) throw missing();
        return doc;
    }
    private BusinessException missing() { return failure("READER_NOT_FOUND", "文档或引用片段已不存在", HttpStatus.NOT_FOUND); }
    private BusinessException invalid() { return failure("READER_INVALID", "阅读位置或分页参数无效", HttpStatus.BAD_REQUEST); }
    private BusinessException failure(String code, String message, HttpStatus status) { return new BusinessException(code, message, status); }
}
