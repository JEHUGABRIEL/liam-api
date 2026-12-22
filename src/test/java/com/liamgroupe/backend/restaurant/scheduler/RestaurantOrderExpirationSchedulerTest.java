package com.liamgroupe.backend.restaurant.scheduler;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RestaurantOrderExpirationSchedulerTest {

    private final RestaurantOrderExpirationService orders = mock(RestaurantOrderExpirationService.class);
    private final RestaurantOrderExpirationScheduler scheduler = new RestaurantOrderExpirationScheduler(orders, 36);
    private final Logger logger = (Logger) LoggerFactory.getLogger(RestaurantOrderExpirationScheduler.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>() {
        @Override
        protected void append(ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            super.append(event);
        }
    };

    @BeforeEach
    void captureLogs() {
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void detachLogs() {
        logger.detachAppender(logs);
        logs.stop();
    }

    @Test
    void correlatesStartAndResultAndLogsTheReferencesReturnedByTheService() {
        when(orders.cancelExpiredGuestOrders(any(), eq(36L))).thenReturn(List.of("OGAB-20250115-0001"));

        scheduler.expireGuestOrders();

        assertThat(logs.list).hasSize(2).extracting(ILoggingEvent::getLevel).containsOnly(Level.INFO);
        String traceId = logs.list.getFirst().getMDCPropertyMap().get("traceId");
        assertThat(traceId).isNotBlank();
        assertThat(logs.list).allSatisfy(event -> assertThat(event.getMDCPropertyMap()).containsEntry("traceId", traceId));
        assertThat(logs.list.getFirst().getFormattedMessage()).startsWith("Restaurant order expiration task started");
        assertThat(logs.list.getLast().getFormattedMessage())
                .startsWith("Cancelled 1 expired restaurant orders orderNos=[OGAB-20250115-0001]");
        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    void logsTheExceptionAndKeepsAnExistingTraceId() {
        var error = new IllegalStateException("Échec de recette");
        when(orders.cancelExpiredGuestOrders(any(), eq(36L))).thenThrow(error);

        try (MDC.MDCCloseable ignored = MDC.putCloseable("traceId", "manual-expiration")) {
            scheduler.expireGuestOrders();
            assertThat(MDC.get("traceId")).isEqualTo("manual-expiration");
        }

        assertThat(logs.list).hasSize(2);
        var failure = logs.list.getLast();
        assertThat(failure.getLevel()).isEqualTo(Level.ERROR);
        assertThat(failure.getMDCPropertyMap()).containsEntry("traceId", "manual-expiration");
        assertThat(failure.getThrowableProxy().getMessage()).isEqualTo(error.getMessage());
        assertThat(failure.getThrowableProxy().getStackTraceElementProxyArray()).isNotEmpty();
    }
}
