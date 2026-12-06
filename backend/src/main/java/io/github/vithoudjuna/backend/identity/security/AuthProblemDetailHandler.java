package io.github.vithoudjuna.backend.identity.security;

import jakarta.annotation.Nonnull;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;

@Component
public class AuthProblemDetailHandler implements AuthenticationEntryPoint, AccessDeniedHandler {
    private static final Logger log = LoggerFactory.getLogger(AuthProblemDetailHandler.class);

    private static final String REASON = "reason";

    @Override
    public void commence(@Nonnull HttpServletRequest request, @Nonnull HttpServletResponse response, @Nonnull AuthenticationException authException) throws IOException, ServletException {
        BearerTokenAuthenticationEntryPoint entryPoint = new BearerTokenAuthenticationEntryPoint();
        entryPoint.commence(request, response, authException);

        ProblemDetail problemDetail = toProblemDetail(HttpStatus.UNAUTHORIZED, "Authentication is required to access this resource.", request.getRequestURI());
        writeProblemDetail(response, problemDetail);

        log.atDebug()
                .addKeyValue(REASON, authException.getMessage())
                .log("Authentication failed: {}", authException.getMessage());
    }

    @Override
    public void handle(@Nonnull HttpServletRequest request, @Nonnull HttpServletResponse response, @Nonnull AccessDeniedException accessDeniedException) throws IOException, ServletException {
        BearerTokenAccessDeniedHandler accessDeniedHandler = new BearerTokenAccessDeniedHandler();
        accessDeniedHandler.handle(request, response, accessDeniedException);

        ProblemDetail problemDetail = toProblemDetail(HttpStatus.FORBIDDEN, "You are not allowed to access this resource.", request.getRequestURI());
        writeProblemDetail(response, problemDetail);

        log.atDebug()
                .addKeyValue(REASON, accessDeniedException.getMessage())
                .log("Authorization failed: {}", accessDeniedException.getMessage());
    }

    public ProblemDetail toProblemDetail(HttpStatus httpStatus, String detail, String instance) {
        ProblemDetail problemDetail = ProblemDetail.forStatus(httpStatus.value());
        problemDetail.setTitle(httpStatus.getReasonPhrase());
        problemDetail.setDetail(detail);
        problemDetail.setInstance(URI.create(instance));
        return problemDetail;
    }

    public void writeProblemDetail(HttpServletResponse servletResponse, ProblemDetail problemDetail) throws IOException {
        servletResponse.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        ServletOutputStream outputStream = servletResponse.getOutputStream();
        JsonMapper.shared()
                .writeValue(outputStream, problemDetail);
    }
}
