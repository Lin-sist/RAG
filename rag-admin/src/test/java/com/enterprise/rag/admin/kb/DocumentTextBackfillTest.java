package com.enterprise.rag.admin.kb;

import com.enterprise.rag.admin.controller.DocumentTextBackfillController;
import com.enterprise.rag.admin.kb.mapper.*;
import com.enterprise.rag.admin.kb.service.*;
import com.enterprise.rag.admin.security.*;
import com.enterprise.rag.auth.model.UserPrincipal;
import com.enterprise.rag.common.exception.*;
import com.enterprise.rag.common.model.ApiResponseAdvice;
import com.enterprise.rag.document.parser.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Production MyBatis-Plus, V15 SQL and real transactions; only synthetic documents, no provider. */
class DocumentTextBackfillTest {
    static AnnotationConfigApplicationContext app;
    JdbcTemplate sql;
    DocumentTextBackfillService service;
    DocumentReaderService reader;
    AuthorizationService auth;
    DocumentParser parser;
    final RequestIdentity who = new RequestIdentity(41,901);
    static final String BASE = "/api/knowledge-bases/10/documents/9/reader/backfill";
    static final String BODY = "开头\n" + "前文。".repeat(6000) + "命中😀内容\n末尾可以继续阅读。";
    @BeforeAll static void start() { app = new AnnotationConfigApplicationContext(Config.class); }
    @AfterAll static void close() { app.close(); }
    @BeforeEach void seed() {
        sql = new JdbcTemplate(app.getBean(JdbcDataSource.class)); service = app.getBean(DocumentTextBackfillService.class);
        reader = app.getBean(DocumentReaderService.class); auth = app.getBean(AuthorizationService.class); parser = app.getBean(DocumentParser.class);
        reset(auth,parser); when(parser.supports("md")).thenReturn(true); when(parser.getSupportedTypes()).thenReturn(new String[]{"md"});
        doAnswer(call -> new String(((InputStream)call.getArgument(0)).readAllBytes(),StandardCharsets.UTF_8)).when(parser).parse(any());
        sql.update("DELETE FROM document_text_page"); sql.update("DELETE FROM document_text_snapshot"); sql.update("DELETE FROM document_chunk");
        sql.update("DELETE FROM async_task"); sql.update("DELETE FROM document");
        sql.update("INSERT INTO document(id,tenant_id,kb_id,uploader_id,title,file_type,status,content_hash,deleted,version) VALUES(9,901,10,41,'Synthetic','md','COMPLETED',?,0,3)",DocumentTextSnapshotService.sha256(BODY));
        sql.update("INSERT INTO document_chunk(id,tenant_id,document_id,vector_id,content,chunk_index,start_pos,end_pos,deleted) VALUES(1,901,9,'hit','命中😀内容',0,-1,-1,0)");
    }
    MockMultipartFile file(String body) { return new MockMultipartFile("file","original.MD","application/octet-stream",body.getBytes(StandardCharsets.UTF_8)); }
    DocumentTextBackfillService create(DocumentTextSnapshotMapper snapshots, DocumentParserFactory factory) {
        return new DocumentTextBackfillService(auth,app.getBean(DocumentMapper.class),snapshots,factory,app.getBean(PlatformTransactionManager.class));
    }
    void error(String code, org.junit.jupiter.api.function.Executable action) {
        assertEquals(code,assertThrows(BusinessException.class,action).getErrorCode());
    }
    int snapshots() {return sql.queryForObject("SELECT COUNT(*) FROM document_text_snapshot",Integer.class);}

    @Test void restoresFullTextWithoutTasksAndKeepsAllExistingRowsUnchanged() {
        var before=sql.queryForList("SELECT * FROM document"); var chunks=sql.queryForList("SELECT * FROM document_chunk");
        assertTrue(service.capability(who,10,9).canBackfill()); assertEquals(3,service.capability(who,10,9).expectedRevision());
        assertEquals("FILLED",service.fill(who,10,9,3,file(BODY)).outcome());
        assertEquals(before,sql.queryForList("SELECT * FROM document")); assertEquals(chunks,sql.queryForList("SELECT * FROM document_chunk"));
        assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM async_task",Integer.class));
        assertEquals("PARSED_TEXT",reader.info(who,10,9).mode());
        String version=reader.info(who,10,9).version(); var combined=new StringBuilder(); Integer cursor=0;
        while(cursor!=null) {var page=reader.text(who,10,9,version,cursor); combined.append(page.text());cursor=page.nextCursor();}
        assertEquals(BODY,combined.toString()); var focus=reader.focus(who,10,9,"hit");
        assertEquals("EXACT",focus.location()); assertTrue(focus.cursor()>0); assertEquals("命中😀内容",BODY.substring(focus.start(),focus.end()));
        assertEquals("MARKDOWN_SOURCE_REQUIRED",service.capability(who,10,9).reason());
        var pages=sql.queryForList("SELECT * FROM document_text_page");
        assertEquals("ALREADY_PRESENT",service.fill(who,10,9,3,file(BODY)).outcome());
        assertEquals(pages,sql.queryForList("SELECT * FROM document_text_page")); assertEquals(1,snapshots());
    }
    @Test void wrongFileMissingHashAndRevisionAreRejectedBeforeWrites() {
        error("BACKFILL_TEXT_MISMATCH",()->service.fill(who,10,9,3,file("same name, wrong body")));
        error("BACKFILL_REVISION_CHANGED",()->service.fill(who,10,9,2,file(BODY)));
        error("BACKFILL_INVALID",()->service.fill(who,10,9,-1,file(BODY)));
        error("BACKFILL_INVALID",()->service.fill(who,10,9,null,file(BODY)));
        sql.update("UPDATE document SET content_hash=NULL");
        assertEquals("IDENTITY_UNAVAILABLE",service.capability(who,10,9).reason());
        error("BACKFILL_IDENTITY_UNAVAILABLE",()->service.fill(who,10,9,3,file(BODY))); assertEquals(0,snapshots());
    }
    @Test void rawTextIsNeverTrimmedOrWhitespaceNormalized() {
        error("BACKFILL_TEXT_MISMATCH",()->service.fill(who,10,9,3,file(BODY+"\n")));
        doReturn(BODY.replace("\n","\r\n")).when(parser).parse(any());
        error("BACKFILL_TEXT_MISMATCH",()->service.fill(who,10,9,3,file(BODY))); assertEquals(0,snapshots());
    }
    @Test void differentBinaryCanRestoreTheExactSameParsedText() {
        doReturn(BODY).when(parser).parse(any());
        assertEquals("FILLED",service.fill(who,10,9,3,file("synthetic repackaged input")).outcome());
    }
    @Test void readOnlyAndWrongScopeFailClosed() {
        doThrow(new BusinessException("DENIED","无权修改",HttpStatus.FORBIDDEN)).when(auth).requireKnowledgeBaseWriteAccess(10L,who);
        assertEquals("READ_ONLY",service.capability(who,10,9).reason());
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(BusinessException.class,()->service.fill(who,10,9,3,file(BODY))).getHttpStatus());
        error("BACKFILL_NOT_FOUND",()->service.capability(who,11,9));
        error("BACKFILL_NOT_FOUND",()->service.capability(new RequestIdentity(41,902),10,9));
        doThrow(new BusinessException("DENIED","无权读取",HttpStatus.FORBIDDEN)).when(auth).requireKnowledgeBaseReadAccess(10L,who);
        assertThrows(BusinessException.class,()->service.capability(who,10,9)); verify(parser,never()).parse(any());
    }
    @Test void notReadyUnsupportedTypeAndEmptyInputAreExplicit() {
        error("BACKFILL_INVALID",()->service.fill(who,10,9,3,null));
        error("BACKFILL_INVALID",()->service.fill(who,10,9,3,file("")));
        error("BACKFILL_INVALID",()->service.fill(who,10,9,3,file(" \n")));
        error("BACKFILL_INVALID",()->service.fill(who,10,9,3,new MockMultipartFile("file","wrong.pdf","application/pdf",new byte[]{1})));
        sql.update("UPDATE document SET status='PENDING'"); assertEquals("DOCUMENT_NOT_COMPLETED",service.capability(who,10,9).reason());
        sql.update("UPDATE document SET status='COMPLETED',file_type='exe'"); assertEquals("UNSUPPORTED_TYPE",service.capability(who,10,9).reason());
    }
    @Test void actualByteLimitsRejectLyingMetadataAndOversizedUtf8Text() throws Exception {
        var lying=mock(org.springframework.web.multipart.MultipartFile.class);
        when(lying.getOriginalFilename()).thenReturn("body.md"); when(lying.getSize()).thenReturn(1L);
        when(lying.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[DocumentTextBackfillService.MAX_FILE_BYTES+1]));
        error("BACKFILL_TOO_LARGE",()->service.fill(who,10,9,3,lying)); verify(parser,never()).parse(any());
        doReturn("中".repeat(DocumentTextSnapshotService.MAX_BYTES/3+1)).when(parser).parse(any());
        error("BACKFILL_TOO_LARGE",()->service.fill(who,10,9,3,file("small"))); assertEquals(0,snapshots());
        doReturn(BODY).when(parser).parse(any()); assertEquals("FILLED",service.fill(who,10,9,3,file("small")).outcome());
    }
    @Test void inclusiveFileAndTextLimitsAndSurrogatePaginationWork() {
        String text="a".repeat(16383)+"😀"+"b".repeat(DocumentTextSnapshotService.MAX_BYTES-16383-4);
        sql.update("UPDATE document SET content_hash=?",DocumentTextSnapshotService.sha256(text));
        doReturn(text).when(parser).parse(any());
        var file=new MockMultipartFile("file","body.md",null,new byte[DocumentTextBackfillService.MAX_FILE_BYTES]);
        assertEquals("FILLED",service.fill(who,10,9,3,file).outcome());
        assertEquals(16383,reader.text(who,10,9,reader.info(who,10,9).version(),0).end());
        assertEquals("MARKDOWN_SOURCE_REQUIRED",service.capability(who,10,9).reason());
    }
    @Test void parseFailureReleasesPermitAndDoesNotExposeParserDetails() {
        doThrow(new DocumentParseException("private path and content")).when(parser).parse(any());
        var ex=assertThrows(BusinessException.class,()->service.fill(who,10,9,3,file(BODY)));
        assertEquals("BACKFILL_PARSE_FAILED",ex.getErrorCode()); assertFalse(ex.getMessage().contains("private"));
        doReturn(BODY).when(parser).parse(any()); assertEquals("FILLED",service.fill(who,10,9,3,file(BODY)).outcome());
    }
    @Test void orphanMissingAndCorruptedPagesAreNotOverwritten() {
        sql.update("INSERT INTO document_text_page(tenant_id,document_id,start_pos,end_pos,content) VALUES(901,9,0,1,'x')");
        assertEquals("SNAPSHOT_CONFLICT",service.capability(who,10,9).reason());
        error("BACKFILL_SNAPSHOT_CONFLICT",()->service.fill(who,10,9,3,file(BODY))); assertEquals(0,snapshots());
        sql.update("DELETE FROM document_text_page"); service.fill(who,10,9,3,file(BODY));
        sql.update("DELETE FROM document_text_page WHERE start_pos>0");
        assertEquals("SNAPSHOT_CONFLICT",service.capability(who,10,9).reason());
        error("BACKFILL_SNAPSHOT_CONFLICT",()->service.fill(who,10,9,3,file(BODY)));
        sql.update("UPDATE document_text_page SET content='corrupted'");
        assertEquals("SNAPSHOT_CONFLICT",service.capability(who,10,9).reason());
    }
    @Test void pageInsertFailureRollsBackSnapshotAndEarlierPages() {
        var mapper=mock(DocumentTextSnapshotMapper.class,org.mockito.AdditionalAnswers.delegatesTo(app.getBean(DocumentTextSnapshotMapper.class)));
        doThrow(new IllegalStateException("synthetic page failure")).when(mapper).insertPage(eq(901L),eq(9L),argThat(p->p.startPos()>0));
        var failing=create(mapper,app.getBean(DocumentParserFactory.class));
        error("BACKFILL_SAVE_FAILED",()->failing.fill(who,10,9,3,file(BODY)));
        assertEquals(0,snapshots()); assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM document_text_page",Integer.class));
        assertEquals("FILLED",service.fill(who,10,9,3,file(BODY)).outcome());
    }
    @Test void versionStatusDeletionAndPermissionChangesDuringParsingPreventLateWrite() {
        doAnswer(c->{sql.update("UPDATE document SET version=4");return BODY;}).when(parser).parse(any());
        error("BACKFILL_REVISION_CHANGED",()->service.fill(who,10,9,3,file(BODY))); sql.update("UPDATE document SET version=3");
        doAnswer(c->{sql.update("UPDATE document SET status='FAILED'");return BODY;}).when(parser).parse(any());
        error("BACKFILL_DOCUMENT_NOT_COMPLETED",()->service.fill(who,10,9,3,file(BODY))); sql.update("UPDATE document SET status='COMPLETED'");
        doAnswer(c->{doThrow(new BusinessException("DENIED","已失去权限",HttpStatus.FORBIDDEN)).when(auth).requireKnowledgeBaseWriteAccess(10L,who);return BODY;}).when(parser).parse(any());
        assertThrows(BusinessException.class,()->service.fill(who,10,9,3,file(BODY))); reset(auth);
        doAnswer(c->{doThrow(new BusinessException("KB_001","知识库已删除",HttpStatus.NOT_FOUND)).when(auth).requireKnowledgeBaseReadAccess(10L,who);return BODY;}).when(parser).parse(any());
        error("KB_001",()->service.fill(who,10,9,3,file(BODY))); reset(auth);
        doAnswer(c->{sql.update("UPDATE document SET content_hash=?",DocumentTextSnapshotService.sha256("another version"));return BODY;}).when(parser).parse(any());
        error("BACKFILL_SNAPSHOT_CONFLICT",()->service.fill(who,10,9,3,file(BODY)));
        sql.update("UPDATE document SET content_hash=?",DocumentTextSnapshotService.sha256(BODY));
        doAnswer(c->{sql.update("UPDATE document SET deleted=1");return BODY;}).when(parser).parse(any());
        error("BACKFILL_NOT_FOUND",()->service.fill(who,10,9,3,file(BODY))); assertEquals(0,snapshots());
    }
    @Test void concurrentParserIsBusyAndReleasesPermitAfterCompletion() throws Exception {
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
        doAnswer(c->{entered.countDown();assertTrue(release.await(5,TimeUnit.SECONDS));return BODY;}).when(parser).parse(any());
        try {
            var first=pool.submit(()->service.fill(who,10,9,3,file(BODY))); assertTrue(entered.await(5,TimeUnit.SECONDS));
            error("BACKFILL_BUSY",()->service.fill(who,10,9,3,file(BODY)));release.countDown();
            assertEquals("FILLED",first.get(5,TimeUnit.SECONDS).outcome());
            assertEquals("ALREADY_PRESENT",service.fill(who,10,9,3,file(BODY)).outcome());
        } finally {release.countDown();pool.shutdownNow();}
    }
    @Test void simultaneousProcessesSerializeOnDocumentAndPublishOnce() throws Exception {
        var barrier=new CyclicBarrier(2);var pool=Executors.newFixedThreadPool(2);
        doAnswer(c->{barrier.await(5,TimeUnit.SECONDS);return BODY;}).when(parser).parse(any());
        var other=create(app.getBean(DocumentTextSnapshotMapper.class),app.getBean(DocumentParserFactory.class));
        try {
            var first=pool.submit(()->service.fill(who,10,9,3,file(BODY))); var second=pool.submit(()->other.fill(who,10,9,3,file(BODY)));
            assertEquals(Set.of("FILLED","ALREADY_PRESENT"),Set.of(first.get(8,TimeUnit.SECONDS).outcome(),second.get(8,TimeUnit.SECONDS).outcome()));assertEquals(1,snapshots());
        } finally {pool.shutdownNow();}
    }
    @Test void deletionHoldingDocumentLockRejectsDelayedPublisher() throws Exception {
        var locked=new CountDownLatch(1);var release=new CountDownLatch(1);var parsed=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
        var tx=new TransactionTemplate(app.getBean(PlatformTransactionManager.class));
        doAnswer(c->{parsed.countDown();return BODY;}).when(parser).parse(any());
        try {
            var deleting=pool.submit(()->tx.execute(status->{app.getBean(DocumentMapper.class).lockByTenantAndIdForUpdate(901,9);locked.countDown();
                try {assertTrue(release.await(5,TimeUnit.SECONDS));}catch(InterruptedException e){throw new RuntimeException(e);}
                sql.update("UPDATE document SET deleted=1");return null;}));
            assertTrue(locked.await(5,TimeUnit.SECONDS));var filling=pool.submit(()->assertThrows(BusinessException.class,()->service.fill(who,10,9,3,file(BODY))));
            assertTrue(parsed.await(5,TimeUnit.SECONDS));release.countDown();deleting.get(5,TimeUnit.SECONDS);
            assertEquals("BACKFILL_NOT_FOUND",filling.get(5,TimeUnit.SECONDS).getErrorCode());assertEquals(0,snapshots());
        } finally {release.countDown();pool.shutdownNow();}
    }
    @Test void canonicalDeleteAlsoClearsManuallyRestoredText() {
        service.fill(who,10,9,3,file(BODY));sql.update("DELETE FROM document_chunk");
        assertTrue(app.getBean(DocumentService.class).delete(901L,9L));assertEquals(0,snapshots());
        assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM document_text_page",Integer.class));
    }
    @Test void realParsersRestoreSyntheticTxtMarkdownDocxAndPdf() throws Exception {
        var factory=new DocumentParserFactory(List.of(new PlainTextParser(),new MarkdownParser(),new WordParser(),new PdfParser()));
        var real=create(app.getBean(DocumentTextSnapshotMapper.class),factory);
        var inputs=new LinkedHashMap<String,byte[]>();inputs.put("txt","纯文本😀\n末尾".getBytes(StandardCharsets.UTF_8));inputs.put("md","# 标题\n正文\n末尾".getBytes(StandardCharsets.UTF_8));
        // Build the input with the JDK ZIP writer, so the fixture does not depend on POI's document writer.
        try(var out=new ByteArrayOutputStream()) {
            try(var zip=new java.util.zip.ZipOutputStream(out)) {
                var parts=Map.of(
                    "[Content_Types].xml", "<?xml version=\"1.0\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>",
                    "_rels/.rels", "<?xml version=\"1.0\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>",
                    "word/document.xml", "<?xml version=\"1.0\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body><w:p><w:r><w:t>Synthetic DOCX body</w:t></w:r></w:p></w:body></w:document>");
                for(var part:parts.entrySet()) {zip.putNextEntry(new java.util.zip.ZipEntry(part.getKey()));zip.write(part.getValue().getBytes(StandardCharsets.UTF_8));zip.closeEntry();}
            }inputs.put("docx",out.toByteArray());
        }
        try(var doc=new org.apache.pdfbox.pdmodel.PDDocument();var out=new ByteArrayOutputStream()) {
            var page=new org.apache.pdfbox.pdmodel.PDPage();doc.addPage(page);
            try(var stream=new org.apache.pdfbox.pdmodel.PDPageContentStream(doc,page)) {
                stream.beginText();stream.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA),12);stream.newLineAtOffset(20,700);stream.showText("Synthetic PDF body");stream.endText();
            }doc.save(out);inputs.put("pdf",out.toByteArray());
        }
        for(var entry:inputs.entrySet()) {
            sql.update("DELETE FROM document_text_page");sql.update("DELETE FROM document_text_snapshot");
            String parsed=factory.getParser(entry.getKey()).orElseThrow().parse(new ByteArrayInputStream(entry.getValue()));
            sql.update("UPDATE document SET file_type=?,content_hash=?",entry.getKey(),DocumentTextSnapshotService.sha256(parsed));
            assertEquals("FILLED",real.fill(who,10,9,3,new MockMultipartFile("file","synthetic."+entry.getKey(),null,entry.getValue())).outcome());
            String expected = MarkdownReadingSource.supports(entry.getKey()) ? MarkdownReadingSource.fromBytes(entry.getValue()) : parsed;
            assertEquals(expected,sql.queryForObject("SELECT content FROM document_text_snapshot",String.class));
        }
    }
    @Test void productionAdviceHandlesAuthValidationAndSuccessWithoutDoubleWrapping() throws Exception {
        var limiter=mock(com.enterprise.rag.common.ratelimit.RateLimiter.class);
        when(limiter.tryAcquire(any(),anyString(),any())).thenReturn(com.enterprise.rag.common.ratelimit.RateLimitResult.allowed(4,999));
        var mvc=MockMvcBuilders.standaloneSetup(new DocumentTextBackfillController(service,new CurrentUserService(),limiter))
                .setControllerAdvice(new ApiResponseAdvice(new ObjectMapper()),new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        try {
            mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(UserPrincipal.builder().id(41L).tenantId(901L).username("synthetic").enabled(true).roles(Set.of("USER")).build(),null,List.of()));
            mvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                    .andExpect(jsonPath("$.data.canBackfill").value(true)).andExpect(jsonPath("$.data.data").doesNotExist()).andExpect(jsonPath("$.data.contentHash").doesNotExist());
            mvc.perform(multipart(BASE).param("expectedRevision","3")).andExpect(status().isBadRequest());
            mvc.perform(multipart(BASE).file(file(BODY)).param("expectedRevision","bad")).andExpect(status().isBadRequest());
            mvc.perform(multipart(BASE).file(file("wrong")).param("expectedRevision","3")).andExpect(status().isConflict()).andExpect(header().string("Cache-Control","no-store"));
            mvc.perform(multipart(BASE).file(file(BODY)).param("expectedRevision","3")).andExpect(status().isOk()).andExpect(jsonPath("$.data.outcome").value("FILLED"));
            verify(limiter,atLeastOnce()).tryAcquire(eq(com.enterprise.rag.common.ratelimit.RateLimitDimension.USER),eq("document-text-backfill:901:41"),eq(com.enterprise.rag.common.ratelimit.RateLimitConfig.slidingWindow(5,60)));
            when(limiter.tryAcquire(any(),anyString(),any())).thenReturn(com.enterprise.rag.common.ratelimit.RateLimitResult.denied(999,60));
            mvc.perform(multipart(BASE).file(file(BODY)).param("expectedRevision","3")).andExpect(status().isTooManyRequests())
                    .andExpect(header().string("Retry-After","60")).andExpect(header().string("Cache-Control","no-store"));
        } finally {SecurityContextHolder.clearContext();}
    }
    @Test void productionHttpFailureStatusesStayPrivateAndPreserveExistingData() throws Exception {
        var limiter=mock(com.enterprise.rag.common.ratelimit.RateLimiter.class);
        when(limiter.tryAcquire(any(),anyString(),any())).thenReturn(com.enterprise.rag.common.ratelimit.RateLimitResult.allowed(4,999));
        var mapper=mock(DocumentTextSnapshotMapper.class,org.mockito.AdditionalAnswers.delegatesTo(app.getBean(DocumentTextSnapshotMapper.class)));
        doThrow(new IllegalStateException("private database failure")).when(mapper).insertPage(eq(901L),eq(9L),any());
        var mvc=MockMvcBuilders.standaloneSetup(new DocumentTextBackfillController(create(mapper,app.getBean(DocumentParserFactory.class)),new CurrentUserService(),limiter))
                .setControllerAdvice(new ApiResponseAdvice(new ObjectMapper()),new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        try {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(UserPrincipal.builder().id(41L).tenantId(901L).username("synthetic").enabled(true).roles(Set.of("USER")).build(),null,List.of()));
            doThrow(new BusinessException("DENIED","无权修改",HttpStatus.FORBIDDEN)).when(auth).requireKnowledgeBaseWriteAccess(10L,who);
            mvc.perform(multipart(BASE).file(file(BODY)).param("expectedRevision","3")).andExpect(status().isForbidden());reset(auth);
            mvc.perform(multipart(BASE.replace("/documents/9/","/documents/99/")).file(file(BODY)).param("expectedRevision","3")).andExpect(status().isNotFound());
            mvc.perform(multipart(BASE).file(new MockMultipartFile("file","large.md",null,new byte[DocumentTextBackfillService.MAX_FILE_BYTES+1])).param("expectedRevision","3")).andExpect(status().isPayloadTooLarge());
            doThrow(new DocumentParseException("private parser failure")).when(parser).parse(any());
            mvc.perform(multipart(BASE).file(file(BODY)).param("expectedRevision","3")).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.message").value("无法解析此文件，请核对文件格式"));
            doReturn(BODY).when(parser).parse(any());
            mvc.perform(multipart(BASE).file(file(BODY)).param("expectedRevision","3")).andExpect(status().isInternalServerError())
                    .andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.errorCode").value("BACKFILL_SAVE_FAILED"));
            assertEquals(0,snapshots());assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM document_text_page",Integer.class));
        } finally {SecurityContextHolder.clearContext();}
    }

    @Configuration(proxyBeanMethods=false)
    @Import({DocumentReaderTest.Config.class,DocumentTextBackfillService.class})
    static class Config {
        @Bean DocumentParser parser() { return mock(DocumentParser.class); }
        @Bean DocumentParserFactory parsers(DocumentParser parser) {return new DocumentParserFactory(List.of(parser));}
    }
}
