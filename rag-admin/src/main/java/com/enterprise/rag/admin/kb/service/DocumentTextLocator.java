package com.enterprise.rag.admin.kb.service;

/** UTF-16, half-open ranges. Never guess among multiple occurrences. */
public final class DocumentTextLocator {
    private DocumentTextLocator() {}
    public record Range(int start, int end) {}
    public static Range locate(String text, String chunk, Integer start, Integer end) {
        if (text == null || chunk == null || chunk.isBlank()) return null;
        if (start != null && end != null && start >= 0 && end > start && end <= text.length()
                && text.substring(start, end).equals(chunk)) return new Range(start, end);
        int match = text.indexOf(chunk);
        if (match >= 0) return text.indexOf(chunk, match + 1) < 0 ? new Range(match, match + chunk.length()) : null;
        Normalized source = normalize(text), target = normalize(chunk);
        if (target.text().isEmpty()) return null;
        match = source.text().indexOf(target.text());
        if (match < 0 || source.text().indexOf(target.text(), match + 1) >= 0) return null;
        return new Range(source.starts()[match], source.ends()[match + target.text().length() - 1]);
    }
    private record Normalized(String text, int[] starts, int[] ends) {}
    private static Normalized normalize(String input) {
        var output = new StringBuilder();
        int[] starts = new int[input.length()], ends = new int[input.length()];
        for (int i = 0; i < input.length();) {
            int begin = i;
            char c = input.charAt(i++);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                while (i < input.length() && (Character.isWhitespace(input.charAt(i)) || Character.isSpaceChar(input.charAt(i)))) i++;
                if (output.isEmpty() || i == input.length()) continue;
                c = ' ';
            }
            starts[output.length()] = begin; ends[output.length()] = i; output.append(c);
        }
        return new Normalized(output.toString(), starts, ends);
    }
}
