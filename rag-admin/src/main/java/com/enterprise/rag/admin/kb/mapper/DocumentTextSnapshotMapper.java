package com.enterprise.rag.admin.kb.mapper;

import com.enterprise.rag.admin.kb.entity.DocumentTextSnapshot;
import org.apache.ibatis.annotations.*;

@Mapper
public interface DocumentTextSnapshotMapper {
    @Select("SELECT tenant_id, document_id, content_hash, text_sha256, text_length, format_version FROM document_text_snapshot WHERE tenant_id=#{tenantId} AND document_id=#{documentId}")
    DocumentTextSnapshot metadata(@Param("tenantId") long tenantId, @Param("documentId") long documentId);

    @Select("SELECT content FROM document_text_snapshot WHERE tenant_id=#{tenantId} AND document_id=#{documentId} AND text_sha256=#{version}")
    String content(@Param("tenantId") long tenantId, @Param("documentId") long documentId, @Param("version") String version);

    @Insert("INSERT INTO document_text_snapshot (tenant_id,document_id,content_hash,text_sha256,text_length,format_version,content) VALUES (#{tenantId},#{documentId},#{contentHash},#{textSha256},#{textLength},#{formatVersion},#{content})")
    int insert(DocumentTextSnapshot snapshot);

    record Page(Integer startPos, Integer endPos, String content) {}

    @Insert("INSERT INTO document_text_page (tenant_id,document_id,start_pos,end_pos,content) VALUES (#{tenantId},#{documentId},#{page.startPos},#{page.endPos},#{page.content})")
    int insertPage(@Param("tenantId") long tenantId, @Param("documentId") long documentId, @Param("page") Page page);

    @Select("SELECT p.start_pos, p.end_pos, p.content FROM document_text_page p JOIN document_text_snapshot s ON s.tenant_id=p.tenant_id AND s.document_id=p.document_id WHERE p.tenant_id=#{tenantId} AND p.document_id=#{documentId} AND s.text_sha256=#{version} AND p.start_pos=#{cursor}")
    Page page(@Param("tenantId") long tenantId, @Param("documentId") long documentId, @Param("version") String version, @Param("cursor") int cursor);

    @Select("SELECT start_pos FROM document_text_page WHERE tenant_id=#{tenantId} AND document_id=#{documentId} AND start_pos <= #{position} AND end_pos > #{position} ORDER BY start_pos DESC LIMIT 1")
    Integer pageStart(@Param("tenantId") long tenantId, @Param("documentId") long documentId, @Param("position") int position);

    @Select("SELECT p.start_pos FROM document_text_page p JOIN document_text_snapshot s ON s.tenant_id=p.tenant_id AND s.document_id=p.document_id WHERE p.tenant_id=#{tenantId} AND p.document_id=#{documentId} AND s.text_sha256=#{version} ORDER BY p.start_pos LIMIT #{limit}")
    java.util.List<Integer> pageCursors(@Param("tenantId") long tenantId, @Param("documentId") long documentId,
            @Param("version") String version, @Param("limit") int limit);

    /** Bounded integrity reads also detect orphan pages, without relying on a snapshot join. */
    @Select("SELECT start_pos,end_pos,LEFT(content,16385) AS content FROM document_text_page WHERE tenant_id=#{tenantId} AND document_id=#{documentId} ORDER BY start_pos LIMIT 1025")
    java.util.List<Page> backfillPages(@Param("tenantId") long tenantId, @Param("documentId") long documentId);

    @Select("SELECT LEFT(content,8388609) FROM document_text_snapshot WHERE tenant_id=#{tenantId} AND document_id=#{documentId}")
    String backfillContent(@Param("tenantId") long tenantId, @Param("documentId") long documentId);

    @Delete("DELETE FROM document_text_page WHERE tenant_id=#{tenantId} AND document_id=#{documentId}")
    int deletePages(@Param("tenantId") long tenantId, @Param("documentId") long documentId);

    @Delete("DELETE FROM document_text_snapshot WHERE tenant_id=#{tenantId} AND document_id=#{documentId}")
    int delete(@Param("tenantId") long tenantId, @Param("documentId") long documentId);
}
