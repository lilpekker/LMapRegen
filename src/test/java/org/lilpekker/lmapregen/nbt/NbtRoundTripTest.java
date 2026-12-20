package org.lilpekker.lmapregen.nbt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NbtRoundTripTest {

    @TempDir
    Path tempDir;

    @Test
    void roundTripsAllTagTypesThroughGzip() throws IOException {
        Map<String, NbtTag> values = new LinkedHashMap<>();
        values.put("byte", new NbtTag.ByteTag((byte) -7));
        values.put("short", new NbtTag.ShortTag((short) 1234));
        values.put("int", new NbtTag.IntTag(-99_000));
        values.put("long", new NbtTag.LongTag(9_000_000_000L));
        values.put("float", new NbtTag.FloatTag(1.5f));
        values.put("double", new NbtTag.DoubleTag(-2.25));
        values.put("byteArray", new NbtTag.ByteArrayTag(new byte[]{1, 2, 3, -1}));
        values.put("string", new NbtTag.StringTag("Türkçe metin: ğüşiöç"));
        values.put("list", new NbtTag.ListTag(NbtTag.STRING, List.of(
                new NbtTag.StringTag("a"), new NbtTag.StringTag("b"))));
        Map<String, NbtTag> nested = new LinkedHashMap<>();
        nested.put("x", new NbtTag.IntTag(7));
        values.put("compound", new NbtTag.CompoundTag(nested));
        values.put("intArray", new NbtTag.IntArrayTag(new int[]{10, -20, 30}));
        values.put("longArray", new NbtTag.LongArrayTag(new long[]{1L, Long.MIN_VALUE}));
        NbtTag.CompoundTag root = new NbtTag.CompoundTag(values);

        Path file = tempDir.resolve("test.nbt");
        NbtIO.writeGzip(file, root);
        NbtTag.CompoundTag read = NbtIO.readGzip(file, 1024 * 1024, 1024 * 1024);

        assertEquals((byte) -7, ((NbtTag.ByteTag) read.get("byte")).value());
        assertEquals((short) 1234, ((NbtTag.ShortTag) read.get("short")).value());
        assertEquals(-99_000, ((NbtTag.IntTag) read.get("int")).value());
        assertEquals(9_000_000_000L, ((NbtTag.LongTag) read.get("long")).value());
        assertEquals(1.5f, ((NbtTag.FloatTag) read.get("float")).value());
        assertEquals(-2.25, ((NbtTag.DoubleTag) read.get("double")).value());
        assertArrayEquals(new byte[]{1, 2, 3, -1}, read.getByteArray("byteArray"));
        assertEquals("Türkçe metin: ğüşiöç", read.getString("string", ""));
        NbtTag.ListTag list = read.getList("list");
        assertEquals(2, list.value().size());
        assertEquals(NbtTag.STRING, list.elementType());
        assertEquals(7, read.getCompound("compound").getInt("x", 0));
        assertArrayEquals(new int[]{10, -20, 30}, read.getIntArray("intArray"));
        assertArrayEquals(new long[]{1L, Long.MIN_VALUE}, ((NbtTag.LongArrayTag) read.get("longArray")).value());
        assertFalse(read.contains("missing"));
    }

    @Test
    void readsVanillaStyleEmptyListAndEmptyRoot() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeByte(NbtTag.COMPOUND);
            output.writeUTF("");
            output.writeByte(NbtTag.LIST);
            output.writeUTF("empty");
            output.writeByte(NbtTag.END);
            output.writeInt(0);
            output.writeByte(NbtTag.END);
        }
        NbtTag.CompoundTag root = NbtReader.readRoot(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        NbtTag.ListTag list = root.getList("empty");
        assertTrue(list.value().isEmpty());
        assertEquals(NbtTag.END, list.elementType());
    }

    @Test
    void rejectsCorruptAndOversizedInput() throws IOException {
        Path notGzip = tempDir.resolve("bad.schem");
        Files.write(notGzip, new byte[]{1, 2, 3, 4});
        assertThrows(NbtFormatException.class, () -> NbtIO.readGzip(notGzip, 1024, 1024));

        Path file = tempDir.resolve("limit.nbt");
        NbtTag.CompoundTag root = new NbtTag.CompoundTag(Map.of("data", new NbtTag.ByteArrayTag(new byte[2048])));
        NbtIO.writeGzip(file, root);
        assertThrows(NbtFormatException.class, () -> NbtIO.readGzip(file, 1024 * 1024, 512));
        assertThrows(NbtFormatException.class, () -> NbtIO.readGzip(file, 16, 1024 * 1024));
    }

    @Test
    void rejectsUnknownTagTypeAndNegativeLength() throws IOException {
        ByteArrayOutputStream unknown = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(unknown)) {
            output.writeByte(NbtTag.COMPOUND);
            output.writeUTF("");
            output.writeByte(99);
            output.writeUTF("x");
            output.writeByte(0);
        }
        assertThrows(NbtFormatException.class,
                () -> NbtReader.readRoot(new DataInputStream(new ByteArrayInputStream(unknown.toByteArray()))));

        ByteArrayOutputStream negativeLength = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(negativeLength)) {
            output.writeByte(NbtTag.COMPOUND);
            output.writeUTF("");
            output.writeByte(NbtTag.LIST);
            output.writeUTF("list");
            output.writeByte(NbtTag.INT);
            output.writeInt(-1);
            output.writeByte(0);
        }
        assertThrows(NbtFormatException.class,
                () -> NbtReader.readRoot(new DataInputStream(new ByteArrayInputStream(negativeLength.toByteArray()))));
    }

    @Test
    void rejectsDuplicateCompoundKeys() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeByte(NbtTag.COMPOUND);
            output.writeUTF("");
            output.writeByte(NbtTag.INT);
            output.writeUTF("a");
            output.writeInt(1);
            output.writeByte(NbtTag.INT);
            output.writeUTF("a");
            output.writeInt(2);
            output.writeByte(0);
        }
        assertThrows(NbtFormatException.class,
                () -> NbtReader.readRoot(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
    }

    @Test
    void writesRootNameAndPreservesTagKinds() throws IOException {
        NbtTag.CompoundTag root = new NbtTag.CompoundTag(Map.of("n", new NbtTag.IntTag(5)));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            NbtWriter.writeRoot(output, root);
        }
        DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(NbtTag.COMPOUND, input.readByte());
        assertEquals("", input.readUTF());
        NbtTag.CompoundTag read = NbtReader.readRoot(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertInstanceOf(NbtTag.IntTag.class, read.get("n"));
    }
}
