package com.enterprise.rag.admin.controller;

import com.enterprise.rag.admin.kb.service.DocumentReaderService;
import com.enterprise.rag.admin.security.CurrentUserService;
import com.enterprise.rag.common.model.ApiResponse;
import com.enterprise.rag.common.ratelimit.RateLimit;
import com.enterprise.rag.common.ratelimit.RateLimitDimension;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/knowledge-bases/{kbId}/documents/{documentId}/reader")
public class DocumentReaderController {
    private final DocumentReaderService reader;
    private final CurrentUserService users;
    @ModelAttribute
    void privateResponse(HttpServletResponse response) { response.setHeader("Cache-Control", "no-store"); }

    @GetMapping
    @RateLimit(maxRequests=120, windowSeconds=60, dimension=RateLimitDimension.USER)
    public ApiResponse<DocumentReaderService.Info> info(@PathVariable long kbId, @PathVariable long documentId,
            @AuthenticationPrincipal UserDetails user) {
        return ApiResponse.success(reader.info(users.requireIdentity(user), kbId, documentId));
    }
    @GetMapping("/text")
    @RateLimit(maxRequests=120, windowSeconds=60, dimension=RateLimitDimension.USER)
    public ApiResponse<DocumentReaderService.TextPage> text(@PathVariable long kbId, @PathVariable long documentId,
            @RequestParam String version, @RequestParam(defaultValue="0") int cursor, @AuthenticationPrincipal UserDetails user) {
        return ApiResponse.success(reader.text(users.requireIdentity(user), kbId, documentId, version, cursor));
    }
    @GetMapping("/chunks")
    @RateLimit(maxRequests=120, windowSeconds=60, dimension=RateLimitDimension.USER)
    public ApiResponse<DocumentReaderService.ChunkPage> chunks(@PathVariable long kbId, @PathVariable long documentId,
            @RequestParam(defaultValue="-1") int afterIndex, @RequestParam(defaultValue="20") int limit, @AuthenticationPrincipal UserDetails user) {
        return ApiResponse.success(reader.chunks(users.requireIdentity(user), kbId, documentId, afterIndex, limit));
    }
    @GetMapping("/focus")
    @RateLimit(maxRequests=120, windowSeconds=60, dimension=RateLimitDimension.USER)
    public ApiResponse<DocumentReaderService.Focus> focus(@PathVariable long kbId, @PathVariable long documentId,
            @RequestParam String chunkId, @AuthenticationPrincipal UserDetails user) {
        return ApiResponse.success(reader.focus(users.requireIdentity(user), kbId, documentId, chunkId));
    }
}
