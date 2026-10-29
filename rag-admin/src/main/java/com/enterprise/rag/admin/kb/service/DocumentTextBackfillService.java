package com.enterprise.rag.admin.kb.service;

import com.enterprise.rag.admin.kb.entity.Document;
import com.enterprise.rag.admin.kb.entity.DocumentTextSnapshot;
import com.enterprise.rag.admin.kb.mapper.DocumentMapper;
import com.enterprise.rag.admin.kb.mapper.DocumentTextSnapshotMapper;
import com.enterprise.rag.admin.security.AuthorizationService;
import com.enterprise.rag.admin.security.RequestIdentity;
import com.enterprise.rag.common.exception.BusinessException;
import com.enterprise.rag.document.parser.DocumentParserFactory;
import com.enterprise.rag.document.parser.MarkdownReadingSource;
import com.enterprise.rag.document.processor.DocumentInput;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Semaphore;

/** Restores only missing text; deliberately has no index, task, input-store or provider dependency. */
@Service
public class DocumentTextBackfillService {
    public static final int MAX_FILE_BYTES = 10 * 1024 * 1024;
    private final AuthorizationService authorization;
    private final DocumentMapper documents;
    private final DocumentTextSnapshotMapper snapshots;
    private final DocumentParserFactory parsers;
    private final TransactionTemplate transaction;
    private final Semaphore parsing = new Semaphore(1);

    public DocumentTextBackfillService(AuthorizationService authorization, DocumentMapper documents,
            DocumentTextSnapshotMapper snapshots, DocumentParserFactory parsers, PlatformTransactionManager manager) {
        this.authorization = authorization; this.documents = documents; this.snapshots = snapshots; this.parsers = parsers;
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        // The locked recheck must see current permission and KB rows, not an earlier consistent-read snapshot.
        transaction.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public record Capability(boolean canBackfill, String reason, Integer expectedRevision, List<String> allowedTypes,
            int maxFileBytes, int maxTextBytes) {}
    public record Result(String outcome, long documentId, String version) {}

    public Capability capability(RequestIdentity who, long kbId, long docId) {
        Document doc = requireDocument(who, kbId, docId, false);
        try { authorization.requireKnowledgeBaseWriteAccess(kbId, who); }
        catch (BusinessException e) {
            if (e.getHttpStatus() == HttpStatus.FORBIDDEN) return capability(doc, "READ_ONLY");
            throw e;
        }
        String reason = unavailable(doc);
        if (reason == null) reason = snapshotState(who, doc);
        var present = "ALREADY_PRESENT".equals(reason) ? snapshots.metadata(who.tenantId(), docId) : null;
        if (present != null && MarkdownReadingSource.supports(type(doc))
                && Integer.valueOf(1).equals(present.getFormatVersion())) reason = "MARKDOWN_SOURCE_REQUIRED";
        return capability(doc, reason == null ? "ELIGIBLE" : reason);
    }

    private Capability capability(Document doc, String reason) {
        boolean allowed = "ELIGIBLE".equals(reason) || "MARKDOWN_SOURCE_REQUIRED".equals(reason);
        String type = type(doc);
        return new Capability(allowed, reason, allowed ? doc.getVersion() : null,
                parsers.isSupported(type) ? List.of(type) : List.of(), MAX_FILE_BYTES, DocumentTextSnapshotService.MAX_BYTES);
    }

    public Result fill(RequestIdentity who, long kbId, long docId, Integer revision, MultipartFile file) {
        Document original = requireDocument(who, kbId, docId, false);
        authorization.requireKnowledgeBaseWriteAccess(kbId, who);
        if (revision == null || revision < 0 || file == null) throw invalid();
        requireEligibleIdentity(original, revision);
        if (!Objects.equals(type(original), DocumentInput.extractFileType(file.getOriginalFilename()))) throw invalid();
        String state = snapshotState(who, original);
        if ("SNAPSHOT_CONFLICT".equals(state)) throw conflict();
        if (!parsing.tryAcquire()) throw failure("BACKFILL_BUSY", "正在处理其他正文，请稍后再试", HttpStatus.TOO_MANY_REQUESTS);
        try {
            byte[] bytes;
            try (var input = file.getInputStream()) { bytes = input.readNBytes(MAX_FILE_BYTES + 1); }
            catch (IOException e) { throw failure("BACKFILL_READ_FAILED", "文件读取失败，请重新选择文件", HttpStatus.UNPROCESSABLE_ENTITY); }
            if (bytes.length > MAX_FILE_BYTES) throw tooLarge();
            if (bytes.length == 0) throw invalid();
            String text;
            try { text = parsers.getParser(type(original)).orElseThrow().parse(new ByteArrayInputStream(bytes)); }
            catch (RuntimeException e) { throw failure("BACKFILL_PARSE_FAILED", "无法解析此文件，请核对文件格式", HttpStatus.UNPROCESSABLE_ENTITY); }
            if (text == null || text.isBlank()) throw invalid();
            if (text.length() > DocumentTextSnapshotService.MAX_BYTES
                    || text.getBytes(StandardCharsets.UTF_8).length > DocumentTextSnapshotService.MAX_BYTES) throw tooLarge();
            if (!DocumentTextSnapshotService.sha256(text).equals(original.getContentHash()))
                throw failure("BACKFILL_TEXT_MISMATCH", "文件正文与原索引不一致，请选择当时使用的文件", HttpStatus.CONFLICT);
            String source = MarkdownReadingSource.supports(type(original)) ? MarkdownReadingSource.fromBytes(bytes) : null;
            // Custom/test parser implementations cannot accidentally publish a source unrelated to the indexed text.
            if (source != null && !Objects.equals(MarkdownReadingSource.project(source).text(), text)) source = null;
            final String reading = source == null ? text : source;
            final int format = source == null ? 1 : 2;
            if (reading.length() > DocumentTextSnapshotService.MAX_BYTES || reading.getBytes(StandardCharsets.UTF_8).length > DocumentTextSnapshotService.MAX_BYTES) throw tooLarge();
            try { return transaction.execute(status -> publish(who, kbId, docId, revision, original.getContentHash(), reading, format)); }
            catch (BusinessException e) { throw e; }
            catch (RuntimeException e) { throw failure("BACKFILL_SAVE_FAILED", "正文未能确认保存，请先检查正文状态再重试", HttpStatus.INTERNAL_SERVER_ERROR); }
        } finally { parsing.release(); }
    }

    private Result publish(RequestIdentity who, long kbId, long docId, int revision, String hash, String text, int format) {
        Document doc = requireDocument(who, kbId, docId, true);
        authorization.requireKnowledgeBaseWriteAccess(kbId, who);
        requireEligibleIdentity(doc, revision);
        if (!Objects.equals(hash, doc.getContentHash())) throw conflict();
        String state = snapshotState(who, doc);
        if ("SNAPSHOT_CONFLICT".equals(state)) throw conflict();
        var existing = snapshots.metadata(who.tenantId(), docId);
        if ("ALREADY_PRESENT".equals(state)) {
            if (format != 2 || !Integer.valueOf(1).equals(existing.getFormatVersion())) return new Result("ALREADY_PRESENT", docId, existing.getTextSha256());
            snapshots.deletePages(who.tenantId(), docId); snapshots.delete(who.tenantId(), docId);
        }
        var snapshot = new DocumentTextSnapshot();
        snapshot.setTenantId(who.tenantId()); snapshot.setDocumentId(docId); snapshot.setContentHash(hash);
        String version = DocumentTextSnapshotService.sha256(text);
        snapshot.setTextSha256(version); snapshot.setTextLength(text.length()); snapshot.setFormatVersion(format); snapshot.setContent(text);
        snapshots.insert(snapshot);
        for (var page : DocumentTextSnapshotService.pages(text, format)) snapshots.insertPage(who.tenantId(), docId, page);
        return new Result("FILLED", docId, version);
    }

    /** Existing data must be complete and identical, including actual page content. Never repair it implicitly. */
    private String snapshotState(RequestIdentity who, Document doc) {
        var saved = snapshots.metadata(who.tenantId(), doc.getId());
        var pages = snapshots.backfillPages(who.tenantId(), doc.getId());
        if (saved == null) return pages.isEmpty() ? null : "SNAPSHOT_CONFLICT";
        int format = Integer.valueOf(2).equals(saved.getFormatVersion()) ? 2 : 1;
        if (!Objects.equals(saved.getContentHash(), doc.getContentHash())
                || (format == 1 && !Objects.equals(saved.getTextSha256(), doc.getContentHash()))
                || (format == 2 && !MarkdownReadingSource.supports(type(doc)))
                || (!Integer.valueOf(1).equals(saved.getFormatVersion()) && format != 2) || saved.getTextLength() == null
                || saved.getTextLength() <= 0 || saved.getTextLength() > DocumentTextSnapshotService.MAX_BYTES) return "SNAPSHOT_CONFLICT";
        String text = snapshots.backfillContent(who.tenantId(), doc.getId());
        if (text == null || text.length() != saved.getTextLength() || text.getBytes(StandardCharsets.UTF_8).length > DocumentTextSnapshotService.MAX_BYTES
                || !Objects.equals(DocumentTextSnapshotService.sha256(text), saved.getTextSha256())) return "SNAPSHOT_CONFLICT";
        if (format == 2 && !Objects.equals(DocumentTextSnapshotService.sha256(MarkdownReadingSource.project(text).text()), doc.getContentHash())) return "SNAPSHOT_CONFLICT";
        var expectedPages = DocumentTextSnapshotService.pages(text, format);
        if (pages.size() != expectedPages.size()) return "SNAPSHOT_CONFLICT";
        int cursor = 0;
        for (int i = 0; i < pages.size(); i++) {
            if (!expectedPages.get(i).equals(pages.get(i))) return "SNAPSHOT_CONFLICT";
            cursor = pages.get(i).endPos();
        }
        return cursor == text.length() ? "ALREADY_PRESENT" : "SNAPSHOT_CONFLICT";
    }

    private Document requireDocument(RequestIdentity who, long kbId, long docId, boolean lock) {
        if (kbId <= 0 || docId <= 0) throw invalid();
        if (!lock) authorization.requireKnowledgeBaseReadAccess(kbId, who);
        var doc = lock ? documents.lockByTenantAndIdForUpdate(who.tenantId(), docId) : documents.selectByTenantAndId(who.tenantId(), docId);
        if (doc == null || !Objects.equals(doc.getTenantId(), who.tenantId()) || !Objects.equals(doc.getKbId(), kbId)
                || Integer.valueOf(1).equals(doc.getDeleted()))
            throw failure("BACKFILL_NOT_FOUND", "文档已不存在或不可读取", HttpStatus.NOT_FOUND);
        if (lock) authorization.requireKnowledgeBaseReadAccess(kbId, who);
        return doc;
    }
    private String unavailable(Document doc) {
        if (!"COMPLETED".equals(doc.getStatus())) return "DOCUMENT_NOT_COMPLETED";
        if (doc.getVersion() == null || doc.getVersion() < 0 || doc.getContentHash() == null || !doc.getContentHash().matches("[0-9a-f]{64}")) return "IDENTITY_UNAVAILABLE";
        if (!parsers.isSupported(type(doc))) return "UNSUPPORTED_TYPE";
        return null;
    }
    private void requireEligibleIdentity(Document doc, int revision) {
        String reason = unavailable(doc);
        if (reason != null) throw failure("BACKFILL_" + reason, "此文档的状态、正文指纹或类型不支持补齐", HttpStatus.CONFLICT);
        if (!Objects.equals(doc.getVersion(), revision)) throw failure("BACKFILL_REVISION_CHANGED", "文档已变化，请重新打开后再试", HttpStatus.CONFLICT);
    }
    private String type(Document doc) { return doc.getFileType() == null ? "" : doc.getFileType().trim().toLowerCase(Locale.ROOT); }
    private BusinessException invalid() { return failure("BACKFILL_INVALID", "请选择对应的非空文件，并提供有效文档版本", HttpStatus.BAD_REQUEST); }
    private BusinessException conflict() { return failure("BACKFILL_SNAPSHOT_CONFLICT", "现有正文数据需要核对，不能直接覆盖", HttpStatus.CONFLICT); }
    private BusinessException tooLarge() { return failure("BACKFILL_TOO_LARGE", "文件超过 10 MiB 或解析正文超过 8 MiB，无法补齐", HttpStatus.PAYLOAD_TOO_LARGE); }
    private BusinessException failure(String code, String message, HttpStatus status) { return new BusinessException(code, message, status); }
}
