package org.lilpekker.lmapregen.config;

import java.util.Locale;

public enum DebugMode {
    OFF(false, false),
    ERROR(true, false),
    USAGE(false, true),
    ALL(true, true);

    private final boolean logsErrors;
    private final boolean logsUsage;

    DebugMode(boolean logsErrors, boolean logsUsage) {
        this.logsErrors = logsErrors;
        this.logsUsage = logsUsage;
    }

    public boolean logsErrors() {
        return logsErrors;
    }

    public boolean logsUsage() {
        return logsUsage;
    }

    public static DebugMode parse(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
