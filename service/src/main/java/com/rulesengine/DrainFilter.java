package com.rulesengine;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Before Kubernetes stops a pod, it creates the drain file (preStop in k8s/app.yaml). From then on, every answer
 * tells the client to close its connection, so nobody sends a request on a connection that is about to disappear.
 */
@Component
public class DrainFilter extends OncePerRequestFilter {
    private final Path drainFile;

    public DrainFilter(@Value("${drain-file:/tmp/draining}") Path drainFile) { this.drainFile = drainFile; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (Files.exists(drainFile)) response.setHeader("Connection", "close");
        chain.doFilter(request, response);
    }
}
