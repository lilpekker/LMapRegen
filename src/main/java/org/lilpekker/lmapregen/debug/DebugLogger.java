package org.lilpekker.lmapregen.debug;

import org.lilpekker.lmapregen.config.DebugMode;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class DebugLogger {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Logger logger;
    private volatile DebugMode mode;

    public DebugLogger(Logger logger, DebugMode mode) {
        this.logger = logger;
        this.mode = mode;
    }

    public void setMode(DebugMode mode) {
        this.mode = mode;
    }

    public DebugMode mode() {
        return mode;
    }

    public void error(String message) {
        if (mode.logsErrors()) {
            logger.warning(format("ERROR", message));
        }
    }

    public void error(String message, Throwable throwable) {
        if (mode.logsErrors()) {
            logger.log(Level.WARNING, format("ERROR", message), throwable);
        }
    }

    public void usage(String message) {
        if (mode.logsUsage()) {
            logger.info(format("USAGE", message));
        }
    }

    public void logException(String message, Throwable throwable) {
        logger.log(Level.SEVERE, format("ERROR", message), throwable);
    }

    private static String format(String level, String message) {
        return "[" + LocalDateTime.now().format(TIMESTAMP) + "] [" + level + "] " + message;
    }
}
