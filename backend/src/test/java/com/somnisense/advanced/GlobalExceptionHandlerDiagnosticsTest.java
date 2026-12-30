package com.somnisense.advanced;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.somnisense.advanced.web.GlobalExceptionHandler;
import com.somnisense.advanced.web.RequestCorrelation;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;

class GlobalExceptionHandlerDiagnosticsTest {

    private Logger handlerLogger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        handlerLogger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        appender = new ListAppender<>();
        appender.start();
        handlerLogger.addAppender(appender);
        MDC.clear();
    }

    @AfterEach
    void tearDown() {
        handlerLogger.detachAppender(appender);
        MDC.clear();
    }

    @Test
    void unexpectedExceptionLogsSanitizedDiagnosticsWithCorrelationAndPreservesGenericResponse() {
        String corrId = UUID.randomUUID().toString();
        MDC.put(RequestCorrelation.MDC_KEY, corrId);
        String sentinelOuter = "SECRET_SENTINEL_TOKEN_98765_PATIENT_XYZ";
        String sentinelCause = "C:\\Users\\LORD\\private\\raw_recording.wav";

        RuntimeException cause = new IllegalStateException(sentinelCause);
        RuntimeException ex = new RuntimeException(sentinelOuter, cause);
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/sessions/demo/quality-check");

        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ProblemDetail pd = handler.handleUnexpected(ex, req);

        // HTTP response contract stays generic and unchanged
        assertThat(pd.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(pd.getTitle()).isEqualTo("INTERNAL_ERROR");
        assertThat(pd.getDetail()).isEqualTo("An unexpected internal error occurred.");
        assertThat(pd.getProperties()).containsEntry("errorCode", "INTERNAL_ERROR");
        assertThat(pd.getInstance().toString()).isEqualTo("/api/v1/sessions/demo/quality-check");

        // Server-side log entry emitted with correlation, exception class, bounded frames, and nested cause
        assertThat(appender.list).hasSize(1);
        ILoggingEvent event = appender.list.getFirst();
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getMDCPropertyMap()).containsEntry(RequestCorrelation.MDC_KEY, corrId);
        String kvText = String.valueOf(event.getKeyValuePairs());
        assertThat(kvText).contains("UNEXPECTED_HTTP_500");
        assertThat(kvText).contains("java.lang.RuntimeException");
        assertThat(kvText).contains("java.lang.IllegalStateException");
        assertThat(kvText).contains("GlobalExceptionHandlerDiagnosticsTest#");

        // Sensitive sentinels and filesystem paths must NOT appear in formatted message, key/value pairs, or throwable proxy
        assertThat(event.getFormattedMessage()).doesNotContain(sentinelOuter).doesNotContain(sentinelCause);
        assertThat(kvText).doesNotContain(sentinelOuter).doesNotContain(sentinelCause).doesNotContain(".java");
        assertThat(event.getThrowableProxy()).isNull();
    }

    @Test
    void unexpectedExceptionGeneratesOpaqueCorrelationUuidWhenMdcIsMissing() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/health-probe");
        ProblemDetail pd = handler.handleUnexpected(new IllegalArgumentException("SENSITIVE_MSG_ONLY"), req);

        assertThat(pd.getStatus()).isEqualTo(500);
        assertThat(appender.list).hasSize(1);
        ILoggingEvent event = appender.list.getFirst();
        String kvText = String.valueOf(event.getKeyValuePairs());
        assertThat(kvText).contains(RequestCorrelation.MDC_KEY);
        assertThat(kvText).contains("java.lang.IllegalArgumentException");
        assertThat(kvText).doesNotContain("SENSITIVE_MSG_ONLY");
    }
}
