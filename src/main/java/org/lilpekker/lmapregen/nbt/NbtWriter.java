package org.lilpekker.lmapregen.nbt;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class NbtWriter {

    private NbtWriter() {
    }

    public static void writeRoot(DataOutputStream output, NbtTag.CompoundTag root) throws IOException {
        output.writeByte(NbtTag.COMPOUND);
        writeString(output, "");
        writePayload(output, root);
    }

    private static void writePayload(DataOutputStream output, NbtTag tag) throws IOException {
        switch (tag) {
            case NbtTag.ByteTag byteTag -> output.writeByte(byteTag.value());
            case NbtTag.ShortTag shortTag -> output.writeShort(shortTag.value());
            case NbtTag.IntTag intTag -> output.writeInt(intTag.value());
            case NbtTag.LongTag longTag -> output.writeLong(longTag.value());
            case NbtTag.FloatTag floatTag -> output.writeFloat(floatTag.value());
            case NbtTag.DoubleTag doubleTag -> output.writeDouble(doubleTag.value());
            case NbtTag.ByteArrayTag byteArray -> {
                byte[] bytes = byteArray.value();
                output.writeInt(bytes.length);
                output.write(bytes);
            }
            case NbtTag.StringTag stringTag -> writeString(output, stringTag.value());
            case NbtTag.ListTag listTag -> {
                List<NbtTag> elements = listTag.value();
                byte elementType = elements.isEmpty() ? NbtTag.END : elements.getFirst().id();
                output.writeByte(elementType);
                output.writeInt(elements.size());
                for (NbtTag element : elements) {
                    if (element.id() != elementType) {
                        throw new IOException("NBT listesi farkli turde eleman iceremez.");
                    }
                    writePayload(output, element);
                }
            }
            case NbtTag.CompoundTag compoundTag -> {
                for (Map.Entry<String, NbtTag> entry : compoundTag.value().entrySet()) {
                    NbtTag value = entry.getValue();
                    output.writeByte(value.id());
                    writeString(output, entry.getKey());
                    writePayload(output, value);
                }
                output.writeByte(NbtTag.END);
            }
            case NbtTag.IntArrayTag intArray -> {
                int[] values = intArray.value();
                output.writeInt(values.length);
                for (int value : values) {
                    output.writeInt(value);
                }
            }
            case NbtTag.LongArrayTag longArray -> {
                long[] values = longArray.value();
                output.writeInt(values.length);
                for (long value : values) {
                    output.writeLong(value);
                }
            }
        }
    }

    private static void writeString(DataOutputStream output, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 65_535) {
            throw new IOException("NBT metni 65535 bayttan uzun olamaz.");
        }
        output.writeShort(bytes.length);
        output.write(bytes);
    }
}
