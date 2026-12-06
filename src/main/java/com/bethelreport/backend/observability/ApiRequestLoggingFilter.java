package com.bethelreport.backend.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiRequestLoggingFilter extends OncePerRequestFilter {

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
  }

  @Override
  @SuppressWarnings("PMD.AvoidCatchingGenericException") // Log the failure type before rethrowing.
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain filterChain) throws ServletException, IOException {
    long startedAt = System.nanoTime();
    String failureType = "none";
    int status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
    try {
      filterChain.doFilter(request, response);
      status = response.getStatus();
    } catch (IOException | ServletException | RuntimeException exception) {
      failureType = exception.getClass().getSimpleName();
      if (response.isCommitted()) {
        status = response.getStatus();
      }
      throw exception;
    } finally {
      Object routePattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
      Object route = routePattern == null ? "unmapped" : routePattern;
      long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
      log.atLevel(levelFor(status, failureType))
          .log(
              "event=http.request.completed method={} route={} status={} duration_ms={}"
                  + " failure_type={}",
              request.getMethod(), route, status, durationMs, failureType);
    }
  }

  private Level levelFor(int status, String failureType) {
    if (status >= HttpServletResponse.SC_INTERNAL_SERVER_ERROR || !"none".equals(failureType)) {
      return Level.ERROR;
    }
    return status >= HttpServletResponse.SC_BAD_REQUEST ? Level.WARN : Level.INFO;
  }
}
