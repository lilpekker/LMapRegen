package org.lilpekker.lmapregen.nbt;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class NbtReader {

    private static final int MAX_DEPTH = 256;
    private static final int MAX_LIST_ELEMENTS = 2_000_000;
    private static final int MAX_ARRAY_ELEMENTS = 16_777_216;

    private final DataInputStream input;

    private NbtReader(DataInputStream input) {
        this.input = input;
    }

    public static NbtTag.CompoundTag readRoot(DataInputStream input) throws IOException {
        NbtReader reader = new NbtReader(input);
        byte type = input.readByte();
        if (type != NbtTag.COMPOUND) {
            throw new NbtFormatException("NBT kok etiketi compound olmali (bulunan: " + type + ").");
        }
        reader.readString();
        return reader.readCompound(1);
    }

    private NbtTag readPayload(byte type, int depth) throws IOException {
        if (depth > MAX_DEPTH) {
            throw new NbtFormatException("NBT maksimum ic ice derinligi asildi.");
        }
        return switch (type) {
            case NbtTag.BYTE -> new NbtTag.ByteTag(input.readByte());
            case NbtTag.SHORT -> new NbtTag.ShortTag(input.readShort());
            case NbtTag.INT -> new NbtTag.IntTag(input.readInt());
            case NbtTag.LONG -> new NbtTag.LongTag(input.readLong());
            case NbtTag.FLOAT -> new NbtTag.FloatTag(input.readFloat());
            case NbtTag.DOUBLE -> new NbtTag.DoubleTag(input.readDouble());
            case NbtTag.BYTE_ARRAY -> {
                int length = readLength(MAX_ARRAY_ELEMENTS, "byte dizisi");
                byte[] bytes = input.readNBytes(length);
                if (bytes.length != length) {
                    throw new NbtFormatException("NBT byte dizisi beklenmedik sekilde kesildi.");
                }
                yield new NbtTag.ByteArrayTag(bytes);
            }
            case NbtTag.STRING -> new NbtTag.StringTag(readString());
            case NbtTag.LIST -> readList(depth);
            case NbtTag.COMPOUND -> readCompound(depth);
            case NbtTag.INT_ARRAY -> {
                int length = readLength(MAX_ARRAY_ELEMENTS, "int dizisi");
                int[] values = new int[length];
                for (int i = 0; i < length; i++) {
                    values[i] = input.readInt();
                }
                yield new NbtTag.IntArrayTag(values);
            }
            case NbtTag.LONG_ARRAY -> {
                int length = readLength(MAX_ARRAY_ELEMENTS, "long dizisi");
                long[] values = new long[length];
                for (int i = 0; i < length; i++) {
                    values[i] = input.readLong();
                }
                yield new NbtTag.LongArrayTag(values);
            }
            default -> throw new NbtFormatException("Bilinmeyen NBT etiket turu: " + type);
        };
    }

    private NbtTag.ListTag readList(int depth) throws IOException {
        byte elementType = input.readByte();
        int length = readLength(MAX_LIST_ELEMENTS, "liste");
        if (elementType < NbtTag.END || elementType > NbtTag.LONG_ARRAY) {
            throw new NbtFormatException("Gecersiz NBT liste eleman turu: " + elementType);
        }
        if (elementType == NbtTag.END && length > 0) {
            throw new NbtFormatException("END turundeki NBT listesi eleman iceremez.");
        }
        List<NbtTag> elements = new ArrayList<>(Math.min(length, 1024));
        for (int i = 0; i < length; i++) {
            elements.add(readPayload(elementType, depth + 1));
        }
        return new NbtTag.ListTag(elementType, elements);
    }

    private NbtTag.CompoundTag readCompound(int depth) throws IOException {
        if (depth > MAX_DEPTH) {
            throw new NbtFormatException("NBT maksimum ic ice derinligi asildi.");
        }
        Map<String, NbtTag> values = new LinkedHashMap<>();
        while (true) {
            byte type = input.readByte();
            if (type == NbtTag.END) {
                break;
            }
            if (type < NbtTag.BYTE || type > NbtTag.LONG_ARRAY) {
                throw new NbtFormatException("Bilinmeyen NBT etiket turu: " + type);
            }
            String name = readString();
            if (values.putIfAbsent(name, readPayload(type, depth + 1)) != null) {
                throw new NbtFormatException("NBT compound icinde yinelenen anahtar: " + name);
            }
        }
        return new NbtTag.CompoundTag(values);
    }

    private int readLength(int maximum, String what) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > maximum) {
            throw new NbtFormatException("Gecersiz " + what + " uzunlugu: " + length);
        }
        return length;
    }

    private String readString() throws IOException {
        int length = input.readUnsignedShort();
        byte[] bytes = input.readNBytes(length);
        if (bytes.length != length) {
            throw new NbtFormatException("NBT metni beklenmedik sekilde kesildi.");
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
