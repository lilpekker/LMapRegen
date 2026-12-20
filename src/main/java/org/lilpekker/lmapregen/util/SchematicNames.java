package org.lilpekker.lmapregen.util;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public final class SchematicNames {

    public static final int MAX_LENGTH = 48;
    private static final Pattern VALID = Pattern.compile("[a-z0-9_-]{1," + MAX_LENGTH + "}");

    private SchematicNames() {
    }

    public static Optional<String> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String candidate = raw.trim().toLowerCase(Locale.ROOT);
        return VALID.matcher(candidate).matches() ? Optional.of(candidate) : Optional.empty();
    }

    public static boolean isValid(String normalized) {
        return normalized != null && VALID.matcher(normalized).matches();
    }
}
