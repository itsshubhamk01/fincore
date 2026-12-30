package com.portfolio.fincore.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestIdFilter extends OncePerRequestFilter {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger(RequestIdFilter.class);
    static final String ATTRIBUTE = "fincore.requestId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String id = UUID.randomUUID().toString();
        request.setAttribute(ATTRIBUTE, id);
        response.setHeader("X-Request-Id", id);
        long start = System.nanoTime();
        try (var ignored = MDC.putCloseable("requestId", id)) {
            chain.doFilter(request, response);
            if (request.getRequestURI().startsWith("/api/")) {
                LOG.info("event=api_request requestId={} method={} status={} elapsedMs={}",
                    id, request.getMethod(), response.getStatus(), (System.nanoTime() - start) / 1_000_000);
            }
        }
    }
}
