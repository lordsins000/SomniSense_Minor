package com.somnisense.advanced.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final int MAX_TOP_FRAMES = 8;
    private static final int MAX_CAUSE_DEPTH = 4;
    private static final int MAX_CAUSE_FRAMES = 4;

    @ExceptionHandler(ApiExceptions.ApiProblemException.class)
    public ProblemDetail handleApiProblem(ApiExceptions.ApiProblemException ex, HttpServletRequest req) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
        pd.setTitle(ex.getErrorCode());
        pd.setProperty("errorCode", ex.getErrorCode());
        pd.setInstance(safeInstanceUri(req));
        return pd;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .findFirst()
                .orElse("Request validation failed");
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, msg);
        pd.setTitle("VALIDATION_ERROR");
        pd.setProperty("errorCode", "VALIDATION_ERROR");
        pd.setInstance(safeInstanceUri(req));
        return pd;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, MissingServletRequestPartException.class})
    public ProblemDetail handleBadPayload(Exception ex, HttpServletRequest req) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Malformed request parameter or payload.");
        pd.setTitle("MALFORMED_REQUEST");
        pd.setProperty("errorCode", "MALFORMED_REQUEST");
        pd.setInstance(safeInstanceUri(req));
        return pd;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail handleMaxUpload(MaxUploadSizeExceededException ex, HttpServletRequest req) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, "Uploaded asset exceeds maximum allowed size.");
        pd.setTitle("STREAM_TOO_LARGE");
        pd.setProperty("errorCode", "STREAM_TOO_LARGE");
        pd.setInstance(safeInstanceUri(req));
        return pd;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public void rethrowAccessDenied(AccessDeniedException ex) {
        throw ex;
    }

    @ExceptionHandler({DataAccessException.class, TransactionSystemException.class})
    public ProblemDetail handleDatabaseException(Exception ex, HttpServletRequest req) {
        if (hasSqlState(ex, "42501")) {
            log.atWarn()
                    .addKeyValue("service", "backend")
                    .addKeyValue("event", "RLS_ACCESS_DENIED")
                    .addKeyValue(RequestCorrelation.MDC_KEY, RequestCorrelation.currentOrCreate())
                    .addKeyValue("outcome", "deny")
                    .addKeyValue("error_code", "ACCESS_DENIED")
                    .log("database_rls_denied");
            ProblemDetail pd = ProblemDetail.forStatusAndDetail(
                    HttpStatus.FORBIDDEN,
                    "Access denied by institutional authorization policy."
            );
            pd.setTitle("ACCESS_DENIED");
            pd.setProperty("errorCode", "ACCESS_DENIED");
            pd.setInstance(safeInstanceUri(req));
            return pd;
        }
        return handleUnexpected(ex, req);
    }

    private static boolean hasSqlState(Throwable ex, String targetSqlState) {
        Set<Throwable> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable cur = ex;
        int depth = 0;
        while (cur != null && depth < 12 && seen.add(cur)) {
            if (cur instanceof java.sql.SQLException sqlEx && targetSqlState.equals(sqlEx.getSQLState())) {
                return true;
            }
            cur = cur.getCause();
            depth++;
        }
        return false;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest req) {
        logSanitizedUnexpected(ex);
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred."
        );
        pd.setTitle("INTERNAL_ERROR");
        pd.setProperty("errorCode", "INTERNAL_ERROR");
        pd.setInstance(safeInstanceUri(req));
        return pd;
    }

    private static void logSanitizedUnexpected(Exception ex) {
        // Strictly omit exception messages, request bodies, headers, host paths, and identifiers.
        String prevMdc = MDC.get(RequestCorrelation.MDC_KEY);
        String correlationId = RequestCorrelation.currentOrCreate();
        boolean replaceMdc = prevMdc != null && !prevMdc.equals(correlationId);
        List<String> topFrames = formatBoundedFrames(ex.getStackTrace(), MAX_TOP_FRAMES);
        List<String> causes = formatBoundedCauses(ex.getCause());

        var builder = log.atError()
                .addKeyValue("service", "backend")
                .addKeyValue("event", "UNEXPECTED_HTTP_500");
        if (prevMdc == null) {
            builder = builder.addKeyValue(RequestCorrelation.MDC_KEY, correlationId);
        }
        builder = builder.addKeyValue("outcome", "error")
                .addKeyValue("error_code", "INTERNAL_ERROR")
                .addKeyValue("exception_class", ex.getClass().getName())
                .addKeyValue("exception_frames", topFrames)
                .addKeyValue("cause_chain", causes);

        if (replaceMdc) {
            MDC.put(RequestCorrelation.MDC_KEY, correlationId);
            try {
                builder.log("unexpected_internal_error");
            } finally {
                MDC.put(RequestCorrelation.MDC_KEY, prevMdc);
            }
        } else {
            builder.log("unexpected_internal_error");
        }
    }

    private static List<String> formatBoundedFrames(StackTraceElement[] trace, int limit) {
        if (trace == null || trace.length == 0 || limit <= 0) {
            return List.of();
        }
        int n = Math.min(trace.length, limit);
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            StackTraceElement el = trace[i];
            // Emit class#method:line only; intentionally omit file names and source paths.
            out.add(el.getClassName() + "#" + el.getMethodName() + ":" + el.getLineNumber());
        }
        return out;
    }

    private static List<String> formatBoundedCauses(Throwable rootCause) {
        if (rootCause == null) {
            return List.of();
        }
        List<String> chain = new ArrayList<>();
        Set<Throwable> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable cur = rootCause;
        int depth = 0;
        while (cur != null && depth < MAX_CAUSE_DEPTH && seen.add(cur)) {
            List<String> frames = formatBoundedFrames(cur.getStackTrace(), MAX_CAUSE_FRAMES);
            chain.add(cur.getClass().getName() + "@" + String.join(",", frames));
            cur = cur.getCause();
            depth++;
        }
        return chain;
    }

    private static URI safeInstanceUri(HttpServletRequest req) {
        String raw = req != null ? req.getRequestURI() : null;
        if (raw == null || raw.isBlank()) {
            return URI.create("/");
        }
        try {
            return URI.create(raw);
        } catch (IllegalArgumentException ex) {
            return URI.create("/invalid-uri");
        }
    }
}
