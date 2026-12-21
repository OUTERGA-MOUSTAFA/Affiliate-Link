package com.affiliateLink.common.observability;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

import ch.qos.logback.classic.LoggerContext;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
/**
 * Branche Logback sur le SDK OpenTelemetry (pas de logback-spring.xml) :
 * chaque log part aussi vers le backend OTLP, avec ses champs addKeyValue et le traceId.
 */
@Component
class OpenTelemetryLogbackInstaller implements InitializingBean {

    private final OpenTelemetry openTelemetry;

    OpenTelemetryLogbackInstaller(OpenTelemetry openTelemetry) {
        this.openTelemetry = openTelemetry;
    }

    @Override
    public void afterPropertiesSet() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        OpenTelemetryAppender appender = new OpenTelemetryAppender();
        appender.setContext(context);
        appender.setName("OTEL");
        appender.setCaptureKeyValuePairAttributes(true);   // nos champs event, resultat, raison…
        appender.start();
        context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME).addAppender(appender);
        OpenTelemetryAppender.install(openTelemetry);
    }
}