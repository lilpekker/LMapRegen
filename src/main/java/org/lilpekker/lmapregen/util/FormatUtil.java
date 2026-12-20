package org.lilpekker.lmapregen.util;

import java.util.Locale;

public final class FormatUtil {

    private FormatUtil() {
    }

    public static String bytes(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double kib = bytes / 1024.0;
        if (kib < 1024.0) {
            return String.format(Locale.ROOT, "%.1f KB", kib);
        }
        double mib = kib / 1024.0;
        if (mib < 1024.0) {
            return String.format(Locale.ROOT, "%.2f MB", mib);
        }
        return String.format(Locale.ROOT, "%.2f GB", mib / 1024.0);
    }

    public static String seconds(long milliseconds) {
        return String.format(Locale.ROOT, "%.1f sn", milliseconds / 1000.0);
    }

    public static String number(long value) {
        return String.format(Locale.forLanguageTag("tr-TR"), "%,d", value);
    }

    public static String dimensions(int width, int height, int length) {
        return width + "×" + height + "×" + length;
    }
}
