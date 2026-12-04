package com.mouhin.family.tree.infrastructure.sms;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志模式短信网关脱敏行为测试
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
class LoggingSmsGatewayImplTest {

    private static final String RAW_PHONE = "13700000969";
    private static final String MASKED_PHONE = "137****0969";
    private static final String RAW_CODE = "481926";

    private final LoggingSmsGatewayImpl loggingSmsGatewayImpl = new LoggingSmsGatewayImpl();
    private ListAppender<ILoggingEvent> logAppender;

    @BeforeEach
    void attachAppender() {
        logAppender = new ListAppender<>();
        logAppender.start();
        gatewayLogger().addAppender(logAppender);
    }

    @AfterEach
    void detachAppender() {
        Logger logger = gatewayLogger();
        logger.detachAppender(logAppender);
        logAppender.stop();
    }

    @Test
    void sendVerificationCodeLogsSingleInfoEvent() {
        // Given-When
        loggingSmsGatewayImpl.sendVerificationCode(RAW_PHONE, RAW_CODE);

        // Then
        assertEquals(1, logAppender.list.size());
        assertEquals(Level.INFO, logAppender.list.get(0).getLevel());
    }

    @Test
    void sendVerificationCodeOmitsRawCodeFromMessageAndArguments() {
        // Given-When
        loggingSmsGatewayImpl.sendVerificationCode(RAW_PHONE, RAW_CODE);

        // Then
        ILoggingEvent event = logAppender.list.get(0);
        String formattedMessage = event.getFormattedMessage();
        assertTrue(formattedMessage.contains("codeLength=" + RAW_CODE.length()),
                "message should carry code length instead: " + formattedMessage);
        assertFalse(formattedMessage.contains(RAW_CODE), "raw code must not be logged: " + formattedMessage);
        assertTrue(formattedMessage.contains(MASKED_PHONE),
                "phone should stay masked: " + formattedMessage);
        assertFalse(formattedMessage.contains(RAW_PHONE), "raw phone must not be logged: " + formattedMessage);
        assertFalse(Arrays.asList(event.getArgumentArray()).contains(RAW_CODE),
                "raw code must not stay in log arguments");
    }

    private static Logger gatewayLogger() {
        return (Logger) LoggerFactory.getLogger(LoggingSmsGatewayImpl.class);
    }
}
