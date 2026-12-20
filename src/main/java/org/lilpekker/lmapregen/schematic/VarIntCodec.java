package org.lilpekker.lmapregen.schematic;

import java.io.ByteArrayOutputStream;

public final class VarIntCodec {

    private static final int MAX_VARINT_BYTES = 5;

    private VarIntCodec() {
    }

    public static byte[] encode(int[] values) {
        ByteArrayOutputStream output = new ByteArrayOutputStream(values.length + values.length / 4 + 8);
        for (int value : values) {
            if (value < 0) {
                throw new IllegalArgumentException("Varint degeri negatif olamaz: " + value);
            }
            int remaining = value;
            while ((remaining & ~0x7F) != 0) {
                output.write((remaining & 0x7F) | 0x80);
                remaining >>>= 7;
            }
            output.write(remaining);
        }
        return output.toByteArray();
    }

    public static int[] decode(byte[] bytes, int expectedCount) {
        if (bytes == null) {
            throw new IllegalArgumentException("Varint verisi null olamaz.");
        }
        if (expectedCount < 0) {
            throw new IllegalArgumentException("Beklenen eleman sayisi negatif olamaz.");
        }
        int[] values = new int[expectedCount];
        int index = 0;
        int value = 0;
        int shift = 0;
        for (byte raw : bytes) {
            int current = raw & 0xFF;
            if (shift == 28 && (current & 0xF0) != 0) {
                throw new IllegalArgumentException("Varint degeri 32 bit sinirini asiyor.");
            }
            value |= (current & 0x7F) << shift;
            if ((current & 0x80) == 0) {
                if (index >= expectedCount) {
                    throw new IllegalArgumentException("Beklenenden fazla varint degeri var.");
                }
                values[index++] = value;
                value = 0;
                shift = 0;
            } else {
                shift += 7;
                if (shift >= MAX_VARINT_BYTES * 7) {
                    throw new IllegalArgumentException("Varint degeri cok uzun.");
                }
            }
        }
        if (shift != 0) {
            throw new IllegalArgumentException("Varint verisi yarim kalmis.");
        }
        if (index != expectedCount) {
            throw new IllegalArgumentException("Beklenen " + expectedCount + " varint degeri bulundu: " + index);
        }
        return values;
    }
}
