package com.enterprise.rag.admin.kb;

import com.enterprise.rag.admin.controller.DocumentReaderController;
import com.enterprise.rag.admin.kb.entity.*;
import com.enterprise.rag.admin.kb.mapper.*;
import com.enterprise.rag.admin.kb.service.*;
import com.enterprise.rag.admin.security.*;
import com.enterprise.rag.auth.model.UserPrincipal;
import com.enterprise.rag.common.exception.*;
import com.enterprise.rag.common.model.ApiResponseAdvice;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.mapping.Environment;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.HttpStatus;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real production MyBatis-Plus + Spring transactions + isolated H2; no provider. */
class DocumentReaderTest {
    static AnnotationConfigApplicationContext app;
    JdbcTemplate sql;
    DocumentReaderService reader;
    DocumentTextSnapshotService capture;
    AuthorizationService authorization;
    final RequestIdentity identity = new RequestIdentity(41, 901);
    static final String BASE = "/api/knowledge-bases/10/documents/9/reader";
    @BeforeAll static void start() { app = new AnnotationConfigApplicationContext(Config.class); }
    @AfterAll static void close() { app.close(); }
    @BeforeEach void seed() {
        sql = new JdbcTemplate(app.getBean(JdbcDataSource.class));
        reader = app.getBean(DocumentReaderService.class); capture = app.getBean(DocumentTextSnapshotService.class);
        authorization = app.getBean(AuthorizationService.class); reset(authorization);
        sql.update("DELETE FROM document_text_page"); sql.update("DELETE FROM document_text_snapshot"); sql.update("DELETE FROM document_chunk");
        sql.update("DELETE FROM async_task"); sql.update("DELETE FROM document");
        sql.update("INSERT INTO document(id,tenant_id,kb_id,uploader_id,title,file_type,status,content_hash,deleted) VALUES(9,901,10,41,'Synthetic document','md','COMPLETED','hash',0)");
        sql.update("INSERT INTO async_task(id,tenant_id,task_id,task_type,document_id,owner_id,prepared_content_hash,deleted) VALUES(1,901,'task-9','DOCUMENT_INDEX',9,41,'hash',0)");
        sql.update("INSERT INTO document_chunk(id,tenant_id,document_id,vector_id,content,chunk_index,start_pos,end_pos,deleted) VALUES(1,901,9,'chunk-1','命中😀内容',0,-1,-1,0)");
    }
    void save(String text) { capture.capture(901,"task-9",10,9,"hash",text); }

    @Test void fullSnapshotAndLegacyFallbackUseRealFacts() {
        assertEquals("INDEXED_CHUNKS", reader.info(identity,10,9).mode());
        assertEquals(List.of(-1), reader.info(identity,10,9).pageCursors());
        save("前文\n命中😀内容\n后文");
        var info = reader.info(identity,10,9); assertEquals("PARSED_TEXT",info.mode());
        assertEquals("前文\n命中😀内容\n后文",reader.text(identity,10,9,info.version(),0).text());
        var hit = reader.focus(identity,10,9,"chunk-1"); assertEquals("EXACT",hit.location()); assertEquals(3,hit.start());
        sql.update("DELETE FROM document_text_snapshot"); sql.update("DELETE FROM document_chunk");
        assertEquals("UNAVAILABLE",reader.info(identity,10,9).mode());
    }
    @Test void readyGateContentHashAndIdempotence() {
        save("a"); save("a"); assertEquals(1,sql.queryForObject("SELECT COUNT(*) FROM document_text_snapshot",Integer.class));
        sql.update("UPDATE document SET status='FAILED'");
        assertEquals("UNAVAILABLE",reader.info(identity,10,9).mode());
        assertThrows(BusinessException.class,()->reader.text(identity,10,9,"bad",0));
        sql.update("UPDATE document SET status='COMPLETED',content_hash='different'");
        save("new"); assertEquals("INDEXED_CHUNKS",reader.info(identity,10,9).mode());
    }
    @Test void snapshotCommitsIndependentlyOfOuterRollbackAndRejectsLargeText() {
        new TransactionTemplate(app.getBean(DataSourceTransactionManager.class)).executeWithoutResult(tx->{ save("independent"); tx.setRollbackOnly(); });
        assertEquals("PARSED_TEXT",reader.info(identity,10,9).mode());
        save("中".repeat(DocumentTextSnapshotService.MAX_BYTES / 3 + 1));
        assertEquals("independent",reader.text(identity,10,9,reader.info(identity,10,9).version(),0).text());
    }
    @Test void deletionWinsOverLateCapture() throws Exception {
        save("before delete");
        var locked = new CountDownLatch(1); var release = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var deletion = pool.submit(()->new TransactionTemplate(app.getBean(DataSourceTransactionManager.class)).executeWithoutResult(tx->{
                app.getBean(DocumentMapper.class).lockByTenantAndIdForUpdate(901,9); locked.countDown();
                try { assertTrue(release.await(5,TimeUnit.SECONDS)); } catch(InterruptedException e) { throw new RuntimeException(e); }
                app.getBean(DocumentTextSnapshotMapper.class).deletePages(901,9);
                app.getBean(DocumentTextSnapshotMapper.class).delete(901,9);
                sql.update("UPDATE document SET deleted=1 WHERE id=9");
            }));
            assertTrue(locked.await(5,TimeUnit.SECONDS));
            var late = pool.submit(()->save("late")); release.countDown();
            deletion.get(5,TimeUnit.SECONDS); late.get(5,TimeUnit.SECONDS);
            assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM document_text_snapshot",Integer.class));
            assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM document_text_page",Integer.class));
        } finally { release.countDown(); pool.shutdownNow(); }
    }
    @Test void permissionAndResourceMismatchFailClosed() {
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(BusinessException.class,()->reader.info(new RequestIdentity(41,902),10,9)).getHttpStatus());
        assertThrows(BusinessException.class,()->reader.info(identity,11,9));
        assertThrows(BusinessException.class,()->reader.focus(identity,10,9,"other-document-chunk"));
        doThrow(new BusinessException("DENIED","拒绝",HttpStatus.FORBIDDEN)).when(authorization).requireKnowledgeBaseReadAccess(10L,identity);
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(BusinessException.class,()->reader.info(identity,10,9)).getHttpStatus());
    }
    @Test void textPaginationPreservesEmojiAndRejectsStaleOrSplitCursor() {
        String body = "a".repeat(16383)+"😀"+"b".repeat(20000); save(body);
        String version = reader.info(identity,10,9).version();
        assertEquals(List.of(0,16383,32767), reader.info(identity,10,9).pageCursors());
        var first = reader.text(identity,10,9,version,0); assertEquals(16383,first.end());
        var combined = new StringBuilder(first.text()); Integer cursor = first.nextCursor();
        while(cursor!=null) {var page=reader.text(identity,10,9,version,cursor); combined.append(page.text()); cursor=page.nextCursor();}
        assertEquals(body,combined.toString());
        assertThrows(BusinessException.class,()->reader.text(identity,10,9,version,16384));
        assertThrows(BusinessException.class,()->reader.text(identity,10,9,"old-version",0));
        assertThrows(BusinessException.class,()->reader.text(identity,10,9,version,Integer.MAX_VALUE));
    }
    @Test void actualChunkPaginationAndOversizedChunkAreExplicit() {
        for(int i=1;i<24;i++) sql.update("INSERT INTO document_chunk(id,tenant_id,document_id,vector_id,content,chunk_index,deleted) VALUES(?,901,9,?,?,?,0)",i+1,"c"+i,"text",i);
        var first=reader.chunks(identity,10,9,-1,20); assertEquals(20,first.chunks().size()); assertEquals(19,first.nextAfterIndex());
        assertEquals(4,reader.chunks(identity,10,9,19,20).chunks().size());
        assertThrows(BusinessException.class,()->reader.chunks(identity,10,9,999,20));
        assertThrows(BusinessException.class,()->reader.chunks(identity,10,9,-1,51));
        sql.update("UPDATE document_chunk SET content=? WHERE id=1","中".repeat(100000));
        var large=reader.focus(identity,10,9,"chunk-1"); assertNull(large.chunk().content()); assertEquals("CHUNK_TOO_LARGE",large.chunk().reason());
    }
    @Test void seventyNineChunksExposeFourActualPagesAndNoInventedChunks() {
        for(int i=1;i<79;i++) sql.update("INSERT INTO document_chunk(id,tenant_id,document_id,vector_id,content,chunk_index,deleted) VALUES(?,901,9,?,?,?,0)",i+1,"p"+i,"short",i);
        var info=reader.info(identity,10,9);
        assertEquals(79,info.chunkCount()); assertEquals(List.of(-1,19,39,59),info.pageCursors());
        int read=0;
        for(int i=0;i<info.pageCursors().size();i++) {
            var page=reader.chunks(identity,10,9,info.pageCursors().get(i),20); read+=page.chunks().size();
            assertEquals(i+1<info.pageCursors().size()?info.pageCursors().get(i+1):null,page.nextAfterIndex());
        }
        assertEquals(79,read);
    }
    @Test void sparseChunkIndicesUseRealBoundariesInsteadOfOrdinalArithmetic() {
        for(int i=1;i<24;i++) sql.update("INSERT INTO document_chunk(id,tenant_id,document_id,vector_id,content,chunk_index,deleted) VALUES(?,901,9,?,?,?,0)",i+1,"s"+i,"short",i*3);
        assertEquals(List.of(-1,57),reader.info(identity,10,9).pageCursors());
        assertEquals(4,reader.chunks(identity,10,9,57,20).chunks().size());
    }
    @Test void oversizedPageCatalogIsRejectedRatherThanTruncated() {
        var docs=mock(DocumentMapper.class);var text=mock(DocumentTextSnapshotMapper.class);
        var doc=new Document();doc.setId(9L);doc.setKbId(10L);doc.setTenantId(901L);doc.setStatus("COMPLETED");doc.setContentHash("hash");
        var snapshot=new DocumentTextSnapshot();snapshot.setContentHash("hash");snapshot.setTextSha256("v1");snapshot.setFormatVersion(1);
        when(docs.selectByTenantAndId(901,9)).thenReturn(doc);when(text.metadata(901,9)).thenReturn(snapshot);
        when(text.pageCursors(901,9,"v1",10001)).thenReturn(java.util.stream.IntStream.range(0,10001).boxed().toList());
        var boundedReader=new DocumentReaderService(authorization,docs,mock(DocumentChunkMapper.class),text);
        assertEquals("READER_CATALOG_TOO_LARGE",assertThrows(BusinessException.class,()->boundedReader.info(identity,10,9)).getErrorCode());
    }
    @Test void locatorVerifiesRangesWhitespaceAndAmbiguity() {
        assertEquals(new DocumentTextLocator.Range(2,6),DocumentTextLocator.locate("xx命中内容yy","命中内容",0,4));
        assertEquals(new DocumentTextLocator.Range(0,5),DocumentTextLocator.locate("甲\r\n\n乙","甲 乙",-1,-1));
        assertNull(DocumentTextLocator.locate("重复 / 重复","重复",-1,-1));
        assertEquals(new DocumentTextLocator.Range(5,7),DocumentTextLocator.locate("重复 / 重复","重复",5,7));
        assertNull(DocumentTextLocator.locate("none","missing",-1,-1));
    }
    @Test void serializedChunkLimitIncludesEscapedQuotesAndControlCharacters() throws Exception {
        sql.update("UPDATE document_chunk SET content=? WHERE id=1", "\"\\\n".repeat(60000));
        var focus=reader.focus(identity,10,9,"chunk-1");
        assertEquals("CHUNK_TOO_LARGE",focus.chunk().reason());
        assertTrue(new ObjectMapper().writeValueAsBytes(focus).length < DocumentReaderService.CHUNK_BYTES);
        sql.update("UPDATE document_chunk SET content=? WHERE id=1", "\"".repeat(90000));
        for(int i=1;i<4;i++) sql.update("INSERT INTO document_chunk(id,tenant_id,document_id,vector_id,content,chunk_index,deleted) VALUES(?,901,9,?,?,?,0)",i+1,"e"+i,"\"".repeat(90000),i);
        var page=reader.chunks(identity,10,9,-1,20);
        assertEquals(1,page.chunks().size()); assertNotNull(page.nextAfterIndex());
        assertEquals(List.of(-1,0,1,2),reader.info(identity,10,9).pageCursors());
        assertTrue(new ObjectMapper().writeValueAsBytes(page).length < DocumentReaderService.CHUNK_BYTES);
    }
    @Test void canonicalDeleteClearsSnapshotAndPagesThenRejectsLateCapture() {
        save("parsed正文"); sql.update("DELETE FROM document_chunk");
        assertTrue(app.getBean(DocumentService.class).delete(901L,9L));
        save("late");
        assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM document_text_snapshot",Integer.class));
        assertEquals(0,sql.queryForObject("SELECT COUNT(*) FROM document_text_page",Integer.class));
    }
    @Test void productionHttpAdviceReturnsSingleEnvelopeAndRealAuth() throws Exception {
        MockMvc mvc=MockMvcBuilders.standaloneSetup(new DocumentReaderController(reader,new CurrentUserService()))
                .setControllerAdvice(new ApiResponseAdvice(new ObjectMapper()),new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        try {
            mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    UserPrincipal.builder().id(41L).tenantId(901L).username("synthetic").enabled(true).roles(Set.of("USER")).build(),null,List.of()));
            mvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                    .andExpect(jsonPath("$.data.pageCursors[0]").value(-1)).andExpect(jsonPath("$.data.mode").value("INDEXED_CHUNKS")).andExpect(jsonPath("$.data.data").doesNotExist());
            mvc.perform(get(BASE+"/focus").param("chunkId","missing")).andExpect(status().isNotFound());
            mvc.perform(get(BASE+"/chunks").param("limit","bad")).andExpect(status().isBadRequest());
        } finally { SecurityContextHolder.clearContext(); }
    }

    @Configuration(proxyBeanMethods=false) @EnableTransactionManagement
    @Import({DocumentTextSnapshotService.class,DocumentReaderService.class})
    static class Config {
        @Bean AuthorizationService authorization() { return mock(AuthorizationService.class); }
        @Bean JdbcDataSource database() throws Exception {
            var db=new JdbcDataSource(); db.setURL("jdbc:h2:mem:reader_"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000");
            try(var c=db.getConnection();var s=c.createStatement()) {
                s.execute("CREATE TABLE document(id BIGINT PRIMARY KEY,tenant_id BIGINT,kb_id BIGINT,uploader_id BIGINT,title VARCHAR(255),file_type VARCHAR(20),status VARCHAR(40),content_hash VARCHAR(64),deleted INT,updated_at TIMESTAMP,version INT DEFAULT 0)");
                s.execute("CREATE TABLE document_chunk(id BIGINT PRIMARY KEY,tenant_id BIGINT,document_id BIGINT,vector_id VARCHAR(256),content LONGTEXT,chunk_index INT,start_pos INT,end_pos INT,deleted INT,updated_at TIMESTAMP,version INT DEFAULT 0)");
                s.execute("CREATE TABLE async_task(id BIGINT PRIMARY KEY,tenant_id BIGINT,task_id VARCHAR(64),task_type VARCHAR(64),document_id BIGINT,owner_id BIGINT,prepared_content_hash VARCHAR(64),deleted INT)");
                String migration=new String(Objects.requireNonNull(DocumentReaderTest.class.getResourceAsStream("/db/migration/V15__document_text_snapshot.sql")).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
                s.execute(migration);
            } return db;
        }
        @Bean SqlSessionTemplate sessions(JdbcDataSource db) {
            var config=new com.baomidou.mybatisplus.core.MybatisConfiguration(new Environment("reader",new SpringManagedTransactionFactory(),db));
            config.setMapUnderscoreToCamelCase(true);
            for(var mapper:List.of(DocumentMapper.class,DocumentChunkMapper.class,IndexTaskMapper.class,DocumentTextSnapshotMapper.class)) config.addMapper(mapper);
            config.addInterceptor(new com.enterprise.rag.common.config.MyBatisPlusConfig().mybatisPlusInterceptor());
            return new SqlSessionTemplate(new com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder().build(config));
        }
        @Bean DocumentMapper documents(SqlSessionTemplate s) {return s.getMapper(DocumentMapper.class);}
        @Bean com.enterprise.rag.admin.kb.service.impl.DocumentServiceImpl deleteService(DocumentMapper d,DocumentChunkMapper c) {
            return new com.enterprise.rag.admin.kb.service.impl.DocumentServiceImpl(d,c,mock(KnowledgeBaseMapper.class),
                    mock(com.enterprise.rag.core.vectorstore.VectorStore.class),mock(com.enterprise.rag.core.rag.keyword.KeywordIndex.class),
                    mock(com.enterprise.rag.admin.kb.storage.IndexInputStore.class));
        }
        @Bean DocumentChunkMapper chunks(SqlSessionTemplate s) {return s.getMapper(DocumentChunkMapper.class);}
        @Bean IndexTaskMapper tasks(SqlSessionTemplate s) {return s.getMapper(IndexTaskMapper.class);}
        @Bean DocumentTextSnapshotMapper snapshots(SqlSessionTemplate s) {return s.getMapper(DocumentTextSnapshotMapper.class);}
        @Bean DataSourceTransactionManager transactionManager(JdbcDataSource db) {return new DataSourceTransactionManager(db);}
    }
}
