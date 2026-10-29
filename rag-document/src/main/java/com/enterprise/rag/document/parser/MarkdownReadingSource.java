package com.enterprise.rag.document.parser;

import com.vladsch.flexmark.parser.Parser;
import com.vladsch.flexmark.util.ast.Node;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Reading-only source and projection. The existing retrieval parser is deliberately unchanged. */
public final class MarkdownReadingSource {
    private static final Parser PARSER = Parser.builder().build();
    private MarkdownReadingSource() {}
    public static boolean supports(String type) {
        return type != null && List.of("md", "markdown").contains(type.trim().toLowerCase(Locale.ROOT));
    }
    public static String fromBytes(byte[] bytes) {
        // Match the existing parser's line-ending convention without removing Markdown syntax.
        try (var reader = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))) {
            return reader.lines().collect(Collectors.joining("\n"));
        } catch (java.io.IOException e) { throw new IllegalStateException("MARKDOWN_SOURCE_READ_FAILED"); }
    }
    public record Page(int start, int end, boolean renderable) {}
    public static List<Page> pages(String source, int maxChars) {
        var boundaries = new TreeSet<Integer>(); boundaries.add(0); boundaries.add(source.length());
        for (Node node : PARSER.parse(source).getChildren()) boundaries.add(node.getStartOffset());
        var result = new ArrayList<Page>();
        for (int start = 0; start < source.length();) {
            int hardEnd = Math.min(source.length(), start + maxChars);
            Integer boundary = boundaries.floor(hardEnd);
            int end = boundary != null && boundary > start ? boundary : hardEnd;
            if (end < source.length() && Character.isHighSurrogate(source.charAt(end - 1)) && Character.isLowSurrogate(source.charAt(end))) end--;
            result.add(new Page(start, end, boundaries.contains(start) && boundaries.contains(end)));
            start = end;
        }
        return List.copyOf(result);
    }
    private record Span(int plainStart, int plainEnd, int sourceStart) {}
    public record Range(int start, int end) {}
    public static final class Projection {
        private final String text;
        private final List<Span> spans;
        private final int trimmedStart;
        private Projection(String raw, List<Span> spans) {
            int start = 0; while (start < raw.length() && raw.charAt(start) <= ' ') start++;
            this.trimmedStart = start; this.text = raw.trim(); this.spans = spans;
        }
        public String text() { return text; }
        public Range range(int start, int end) {
            if (start < 0 || end <= start || end > text.length()) return null;
            int a = start + trimmedStart, b = end + trimmedStart, first = -1, last = -1;
            for (var span : spans) {
                if (span.plainEnd() <= a || span.plainStart() >= b) continue;
                int from = span.sourceStart() + Math.max(a, span.plainStart()) - span.plainStart();
                int to = span.sourceStart() + Math.min(b, span.plainEnd()) - span.plainStart();
                if (first < 0) first = from;
                last = to;
            }
            return first >= 0 && last > first ? new Range(first, last) : null;
        }
    }
    public static Projection project(String source) {
        var text = new StringBuilder(); var spans = new ArrayList<Span>();
        extract(PARSER.parse(source), text, spans);
        return new Projection(text.toString(), spans);
    }
    private static void extract(Node node, StringBuilder text, List<Span> spans) {
        if (node.hasChildren()) {
            for (Node child : node.getChildren()) extract(child, text, spans);
        } else {
            String value = node.getChars().toString();
            if (!value.isBlank()) {
                spans.add(new Span(text.length(), text.length() + value.length(), node.getStartOffset()));
                text.append(value); if (!value.endsWith("\n")) text.append(' ');
            }
        }
    }
}
