package com.enterprise.rag.admin.kb;

import com.enterprise.rag.admin.kb.mapper.*;
import com.enterprise.rag.admin.kb.service.*;
import com.enterprise.rag.admin.security.*;
import com.enterprise.rag.document.parser.*;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.mock.web.MockMultipartFile;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MarkdownDocumentReaderTest {
    static AnnotationConfigApplicationContext app;
    JdbcTemplate sql; DocumentReaderService reader; DocumentTextSnapshotService capture; DocumentTextBackfillService backfill;
    final RequestIdentity who=new RequestIdentity(41,901);
    final String source="# 学习路线\n\n前文 **保持段落**。\n\n| 能力 | 验证 |\n| --- | --- |\n| Java | 手写 |\n\n"+"普通段落。\n\n".repeat(3000)+"## 命中部分\n\n这段包含 **命中😀内容**，并且可以继续读。\n\n```java\nint value = 1;\n```\n\n全文末尾。";
    String plain,hash;
    @BeforeAll static void start(){app=new AnnotationConfigApplicationContext(DocumentReaderTest.Config.class);}
    @AfterAll static void close(){app.close();}
    @BeforeEach void seed(){
        sql=new JdbcTemplate(app.getBean(JdbcDataSource.class));reader=app.getBean(DocumentReaderService.class);capture=app.getBean(DocumentTextSnapshotService.class);
        var auth=app.getBean(AuthorizationService.class);reset(auth);
        backfill=new DocumentTextBackfillService(auth,app.getBean(DocumentMapper.class),app.getBean(DocumentTextSnapshotMapper.class),new DocumentParserFactory(List.of(new MarkdownParser())),app.getBean(PlatformTransactionManager.class));
        plain=new MarkdownParser().parse(new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8)));hash=DocumentTextSnapshotService.sha256(plain);
        for(String table:List.of("document_text_page","document_text_snapshot","document_chunk","async_task","document"))sql.update("DELETE FROM "+table);
        sql.update("INSERT INTO document(id,tenant_id,kb_id,uploader_id,title,file_type,status,content_hash,deleted,version) VALUES(9,901,10,41,'Synthetic','md','COMPLETED',?,0,3)",hash);
        sql.update("INSERT INTO async_task(id,tenant_id,task_id,task_type,document_id,owner_id,prepared_content_hash,deleted) VALUES(1,901,'task-9','DOCUMENT_INDEX',9,41,?,0)",hash);
        sql.update("INSERT INTO document_chunk(id,tenant_id,document_id,vector_id,content,chunk_index,start_pos,end_pos,deleted) VALUES(1,901,9,'hit','命中😀内容',0,-1,-1,0)");
    }
    @Test void snapshotRetainsMarkdownAndMapsPlainCitationToActualSource(){
        capture.capture(901,"task-9",10,9,hash,plain,source);
        var info=reader.info(who,10,9);assertEquals("MARKDOWN",info.textFormat());assertNotEquals(hash,info.version());
        var read=new StringBuilder();for(int cursor:info.pageCursors())read.append(reader.text(who,10,9,info.version(),cursor).text());
        assertEquals(source,read.toString());assertTrue(info.markdownFallbackCursors().isEmpty());
        var focus=reader.focus(who,10,9,"hit");assertEquals("EXACT",focus.location());assertEquals("命中😀内容",source.substring(focus.start(),focus.end()));assertTrue(focus.cursor()>0);
        capture.capture(901,"task-9",10,9,hash,plain);assertEquals(info.version(),reader.info(who,10,9).version());
    }
    @Test void legacyMarkdownCanRestoreLayoutWithoutUpdatingDocumentChunksOrTasks(){
        capture.capture(901,"task-9",10,9,hash,plain);
        assertEquals("MARKDOWN_SOURCE_REQUIRED",backfill.capability(who,10,9).reason());
        var docs=sql.queryForList("SELECT * FROM document");var chunks=sql.queryForList("SELECT * FROM document_chunk");var tasks=sql.queryForList("SELECT * FROM async_task");
        var file=new MockMultipartFile("file","same.md",null,source.getBytes(StandardCharsets.UTF_8));
        assertEquals("FILLED",backfill.fill(who,10,9,3,file).outcome());assertEquals("MARKDOWN",reader.info(who,10,9).textFormat());
        assertEquals(docs,sql.queryForList("SELECT * FROM document"));assertEquals(chunks,sql.queryForList("SELECT * FROM document_chunk"));assertEquals(tasks,sql.queryForList("SELECT * FROM async_task"));
        assertEquals("ALREADY_PRESENT",backfill.fill(who,10,9,3,file).outcome());
    }
    @Test void wrongMarkdownCannotReplaceAnExistingPlainSnapshot(){
        capture.capture(901,"task-9",10,9,hash,plain);
        var before=sql.queryForList("SELECT * FROM document_text_snapshot");
        assertThrows(com.enterprise.rag.common.exception.BusinessException.class,()->backfill.fill(who,10,9,3,new MockMultipartFile("file","same.md",null,"# Different file".getBytes(StandardCharsets.UTF_8))));
        assertEquals(before,sql.queryForList("SELECT * FROM document_text_snapshot"));
    }
    @Test void hugeMarkdownBlockRemainsCompleteAndReportsSourceFallbackPages(){
        String big="```\n"+"x".repeat(40000)+"😀\n```";String parsed=new MarkdownParser().parse(new ByteArrayInputStream(big.getBytes(StandardCharsets.UTF_8)));String h=DocumentTextSnapshotService.sha256(parsed);
        sql.update("UPDATE document SET content_hash=?",h);sql.update("UPDATE async_task SET prepared_content_hash=?",h);
        capture.capture(901,"task-9",10,9,h,parsed,big);var info=reader.info(who,10,9);
        assertFalse(info.markdownFallbackCursors().isEmpty());var read=new StringBuilder();for(int cursor:info.pageCursors())read.append(reader.text(who,10,9,info.version(),cursor).text());assertEquals(big,read.toString());
    }
    @Test void failedFormatUpgradeRestoresOriginalPlainSnapshotAndPages(){
        capture.capture(901,"task-9",10,9,hash,plain);
        var before=sql.queryForList("SELECT * FROM document_text_snapshot");var pages=sql.queryForList("SELECT * FROM document_text_page");
        var mapper=mock(DocumentTextSnapshotMapper.class,org.mockito.AdditionalAnswers.delegatesTo(app.getBean(DocumentTextSnapshotMapper.class)));
        doThrow(new IllegalStateException("synthetic page failure")).when(mapper).insertPage(eq(901L),eq(9L),any());
        var failing=new DocumentTextBackfillService(app.getBean(AuthorizationService.class),app.getBean(DocumentMapper.class),mapper,new DocumentParserFactory(List.of(new MarkdownParser())),app.getBean(PlatformTransactionManager.class));
        assertThrows(com.enterprise.rag.common.exception.BusinessException.class,()->failing.fill(who,10,9,3,new MockMultipartFile("file","same.md",null,source.getBytes(StandardCharsets.UTF_8))));
        assertEquals(before,sql.queryForList("SELECT * FROM document_text_snapshot"));assertEquals(pages,sql.queryForList("SELECT * FROM document_text_page"));
    }
    @Test void replacedSnapshotBetweenMetadataAndSourceReadIsAnExplicitVersionConflict(){
        capture.capture(901,"task-9",10,9,hash,plain,source);
        var mapper=mock(DocumentTextSnapshotMapper.class,org.mockito.AdditionalAnswers.delegatesTo(app.getBean(DocumentTextSnapshotMapper.class)));
        doReturn(null).when(mapper).content(eq(901L),eq(9L),anyString());
        var concurrent=new DocumentReaderService(app.getBean(AuthorizationService.class),app.getBean(DocumentMapper.class),app.getBean(DocumentChunkMapper.class),mapper);
        assertEquals("READER_VERSION_CHANGED",assertThrows(com.enterprise.rag.common.exception.BusinessException.class,()->concurrent.info(who,10,9)).getErrorCode());
        assertEquals("READER_VERSION_CHANGED",assertThrows(com.enterprise.rag.common.exception.BusinessException.class,()->concurrent.focus(who,10,9,"hit")).getErrorCode());
    }
}
