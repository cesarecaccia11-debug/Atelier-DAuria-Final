package it.atelierdauria.vendita.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class ProtezioneVendite extends OncePerRequestFilter {
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath()+"/api/vendite/");
    }
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        if (!"GET".equals(request.getMethod()) && (!"1".equals(request.getHeader("X-Atelier-Vendite"))
                || "cross-site".equals(request.getHeader("Sec-Fetch-Site")))) {
            response.sendError(403);
            return;
        }
        chain.doFilter(request,response);
    }
}
