package com.enterprise.rag.admin.controller;

import com.enterprise.rag.admin.kb.service.DocumentTextBackfillService;
import com.enterprise.rag.admin.security.CurrentUserService;
import com.enterprise.rag.common.model.ApiResponse;
import com.enterprise.rag.common.ratelimit.RateLimitDimension;
import com.enterprise.rag.common.ratelimit.RateLimiter;
import com.enterprise.rag.common.ratelimit.RateLimitConfig;
import com.enterprise.rag.common.ratelimit.RateLimitExceededException;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/knowledge-bases/{kbId}/documents/{documentId}/reader/backfill")
public class DocumentTextBackfillController {
    private final DocumentTextBackfillService backfill;
    private final CurrentUserService users;
    private final RateLimiter limiter;
    @ModelAttribute
    void privateResponse(HttpServletResponse response) { response.setHeader("Cache-Control", "no-store"); }

    @GetMapping
    public ApiResponse<DocumentTextBackfillService.Capability> capability(@PathVariable long kbId, @PathVariable long documentId,
            @AuthenticationPrincipal UserDetails user, HttpServletResponse response) {
        var identity = users.requireIdentity(user);
        acquire(identity, response, 120, "document-text-backfill-read:");
        return ApiResponse.success(backfill.capability(identity, kbId, documentId));
    }

    @PostMapping(consumes="multipart/form-data")
    public ApiResponse<DocumentTextBackfillService.Result> fill(@PathVariable long kbId, @PathVariable long documentId,
            @RequestParam(required=false) Integer expectedRevision, @RequestPart(required=false) MultipartFile file,
            @AuthenticationPrincipal UserDetails user, HttpServletResponse response) {
        var identity = users.requireIdentity(user);
        acquire(identity, response, 5, "document-text-backfill:");
        return ApiResponse.success(backfill.fill(identity, kbId, documentId, expectedRevision, file));
    }

    private void acquire(com.enterprise.rag.admin.security.RequestIdentity identity, HttpServletResponse response, int limit, String prefix) {
        // The shared USER annotation key also counts unrelated endpoints; use a feature-specific user quota here.
        // Running here keeps no-store on rate-limit and Redis failures as well.
        var quota = limiter.tryAcquire(RateLimitDimension.USER,
                prefix + identity.tenantId() + ":" + identity.userId(), RateLimitConfig.slidingWindow(limit, 60));
        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(quota.remaining()));
        response.setHeader("X-RateLimit-Reset", String.valueOf(quota.resetTime()));
        if (!quota.allowed()) {
            response.setHeader("Retry-After", String.valueOf(quota.retryAfter()));
            throw new RateLimitExceededException(quota.resetTime(), quota.retryAfter());
        }
    }
}
