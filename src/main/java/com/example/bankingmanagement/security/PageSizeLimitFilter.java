package com.example.bankingmanagement.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Caps the "size" query parameter of every list endpoint at 200 and floors "page" at 0,
 * so one request can't ask the database for millions of rows.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PageSizeLimitFilter extends OncePerRequestFilter {

    static final int MAX_PAGE_SIZE = 200;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String size = request.getParameter("size");
        String page = request.getParameter("page");
        if (size == null && page == null) {
            chain.doFilter(request, response);
            return;
        }
        Map<String, String[]> params = new HashMap<>(request.getParameterMap());
        if (size != null) {
            params.put("size", new String[]{String.valueOf(clamp(size, 1, MAX_PAGE_SIZE, 10))});
        }
        if (page != null) {
            params.put("page", new String[]{String.valueOf(clamp(page, 0, Integer.MAX_VALUE, 0))});
        }
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override public String getParameter(String name) {
                String[] v = params.get(name);
                return v == null || v.length == 0 ? null : v[0];
            }
            @Override public Map<String, String[]> getParameterMap() { return params; }
            @Override public String[] getParameterValues(String name) { return params.get(name); }
            @Override public java.util.Enumeration<String> getParameterNames() {
                return java.util.Collections.enumeration(params.keySet());
            }
        }, response);
    }

    private static int clamp(String raw, int min, int max, int fallback) {
        try {
            long v = Long.parseLong(raw.trim());
            return (int) Math.max(min, Math.min(max, v));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
