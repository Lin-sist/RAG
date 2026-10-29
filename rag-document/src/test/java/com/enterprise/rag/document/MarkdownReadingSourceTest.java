package com.enterprise.rag.document;

import com.enterprise.rag.document.parser.*;
import com.enterprise.rag.document.processor.*;
import com.enterprise.rag.document.chunker.*;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MarkdownReadingSourceTest {
    static final String SOURCE = "# 标题\r\n\r\n段落 **加粗** 和 [链接](https://example.com)。\r\n\r\n- 第一项\r\n- 第二项😀\r\n\r\n| 模块 | 状态 |\r\n| --- | --- |\r\n| 阅读 | 完成 |\r\n\r\n```java\r\nint n = 1;\r\n```\r\n";
    @Test void readingSourceKeepsSyntaxWhileProjectionExactlyMatchesLegacyParser() {
        byte[] bytes=SOURCE.getBytes(StandardCharsets.UTF_8);
        String source=MarkdownReadingSource.fromBytes(bytes);
        assertTrue(source.contains("# 标题\n\n"));assertTrue(source.contains("| --- | --- |"));assertFalse(source.contains("\r"));
        String plain=new MarkdownParser().parse(new ByteArrayInputStream(bytes));
        var projection=MarkdownReadingSource.project(source);assertEquals(plain,projection.text());
        int start=plain.indexOf("加粗");var range=projection.range(start,start+2);assertEquals("加粗",source.substring(range.start(),range.end()));
        assertNull(projection.range(-1,3));
    }
    @Test void sourceIsAttachedToNormalAndDuplicateProcessingWithoutChangingChunkInputOrHash() {
        var chunker=mock(DocumentChunker.class);when(chunker.chunk(anyString(),any())).thenReturn(List.of());
        var processor=new DocumentProcessorImpl(new DocumentParserFactory(List.of(new MarkdownParser())),chunker);
        var result=processor.process(DocumentInput.of(new ByteArrayInputStream(SOURCE.getBytes(StandardCharsets.UTF_8)),"source.md"));
        String plain=new MarkdownParser().parse(new ByteArrayInputStream(SOURCE.getBytes(StandardCharsets.UTF_8)));
        assertEquals(plain,result.rawContent());assertEquals(processor.computeHash(plain),result.contentHash());
        assertEquals(MarkdownReadingSource.fromBytes(SOURCE.getBytes(StandardCharsets.UTF_8)),result.readingMarkdown());
        verify(chunker).chunk(eq(plain),any());
        var duplicate=processor.process(DocumentInput.of(new ByteArrayInputStream(SOURCE.getBytes(StandardCharsets.UTF_8)),"source.md"));
        assertFalse(duplicate.isNew());assertEquals(result.contentHash(),duplicate.contentHash());assertEquals(result.readingMarkdown(),duplicate.readingMarkdown());
        verifyNoMoreInteractions(chunker);
    }
    @Test void pagesPreferWholeBlocksAndExplicitlyMarkOversizedBlocksWithoutLosingEmoji() {
        String source="# heading\n\n"+"paragraph one.\n\n".repeat(100)+"```\n"+"a".repeat(180)+"😀"+"b".repeat(50)+"\n```\n\nlast paragraph\n";
        var pages=MarkdownReadingSource.pages(source,128);var combined=new StringBuilder();
        for(var page:pages) {
            assertTrue(page.end()>page.start());assertTrue(page.end()-page.start()<=128);
            assertFalse(Character.isHighSurrogate(source.charAt(page.end()-1)));
            combined.append(source,page.start(),page.end());
        }
        assertEquals(source,combined.toString());assertTrue(pages.stream().anyMatch(p->!p.renderable()));
        assertTrue(pages.get(pages.size()-1).renderable());
    }
}
