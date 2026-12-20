package org.lilpekker.lmapregen.schematic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VarIntCodecTest {

    @Test
    void roundTripsBoundaryValues() {
        int[] values = {0, 1, 2, 127, 128, 129, 255, 16_383, 16_384, 2_097_151, Integer.MAX_VALUE};
        byte[] encoded = VarIntCodec.encode(values);
        assertArrayEquals(values, VarIntCodec.decode(encoded, values.length));
    }

    @Test
    void encodesKnownSequence() {
        byte[] encoded = VarIntCodec.encode(new int[]{0, 127, 128, 300});
        assertArrayEquals(new byte[]{0x00, 0x7F, (byte) 0x80, 0x01, (byte) 0xAC, 0x02}, encoded);
    }

    @Test
    void handlesEmptyInput() {
        assertEquals(0, VarIntCodec.encode(new int[0]).length);
        assertArrayEquals(new int[0], VarIntCodec.decode(new byte[0], 0));
    }

    @Test
    void rejectsNegativeValuesOnEncode() {
        assertThrows(IllegalArgumentException.class, () -> VarIntCodec.encode(new int[]{1, -1}));
    }

    @Test
    void rejectsWrongElementCount() {
        byte[] encoded = VarIntCodec.encode(new int[]{1, 2, 3});
        assertThrows(IllegalArgumentException.class, () -> VarIntCodec.decode(encoded, 2));
        assertThrows(IllegalArgumentException.class, () -> VarIntCodec.decode(encoded, 4));
        assertThrows(IllegalArgumentException.class, () -> VarIntCodec.decode(encoded, -1));
    }

    @Test
    void rejectsTruncatedAndOverlongData() {
        assertThrows(IllegalArgumentException.class,
                () -> VarIntCodec.decode(new byte[]{(byte) 0x80, 0x01, (byte) 0x80}, 1));
        assertThrows(IllegalArgumentException.class,
                () -> VarIntCodec.decode(new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 0x7F}, 1));
    }
}
