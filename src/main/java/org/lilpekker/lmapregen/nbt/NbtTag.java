package org.lilpekker.lmapregen.nbt;

import java.util.List;
import java.util.Map;

public sealed interface NbtTag permits
        NbtTag.ByteTag,
        NbtTag.ShortTag,
        NbtTag.IntTag,
        NbtTag.LongTag,
        NbtTag.FloatTag,
        NbtTag.DoubleTag,
        NbtTag.ByteArrayTag,
        NbtTag.StringTag,
        NbtTag.ListTag,
        NbtTag.CompoundTag,
        NbtTag.IntArrayTag,
        NbtTag.LongArrayTag {

    byte END = 0;
    byte BYTE = 1;
    byte SHORT = 2;
    byte INT = 3;
    byte LONG = 4;
    byte FLOAT = 5;
    byte DOUBLE = 6;
    byte BYTE_ARRAY = 7;
    byte STRING = 8;
    byte LIST = 9;
    byte COMPOUND = 10;
    byte INT_ARRAY = 11;
    byte LONG_ARRAY = 12;

    byte id();

    record ByteTag(byte value) implements NbtTag {
        @Override
        public byte id() {
            return BYTE;
        }
    }

    record ShortTag(short value) implements NbtTag {
        @Override
        public byte id() {
            return SHORT;
        }
    }

    record IntTag(int value) implements NbtTag {
        @Override
        public byte id() {
            return INT;
        }
    }

    record LongTag(long value) implements NbtTag {
        @Override
        public byte id() {
            return LONG;
        }
    }

    record FloatTag(float value) implements NbtTag {
        @Override
        public byte id() {
            return FLOAT;
        }
    }

    record DoubleTag(double value) implements NbtTag {
        @Override
        public byte id() {
            return DOUBLE;
        }
    }

    record ByteArrayTag(byte[] value) implements NbtTag {
        @Override
        public byte id() {
            return BYTE_ARRAY;
        }
    }

    record StringTag(String value) implements NbtTag {
        @Override
        public byte id() {
            return STRING;
        }
    }

    record ListTag(byte elementType, List<NbtTag> value) implements NbtTag {
        @Override
        public byte id() {
            return LIST;
        }
    }

    record CompoundTag(Map<String, NbtTag> value) implements NbtTag {
        @Override
        public byte id() {
            return COMPOUND;
        }

        public NbtTag get(String key) {
            return value.get(key);
        }

        public boolean contains(String key) {
            return value.containsKey(key);
        }

        public CompoundTag getCompound(String key) {
            return value.get(key) instanceof CompoundTag compound ? compound : null;
        }

        public ListTag getList(String key) {
            return value.get(key) instanceof ListTag list ? list : null;
        }

        public String getString(String key, String fallback) {
            return value.get(key) instanceof StringTag string ? string.value() : fallback;
        }

        public int getInt(String key, int fallback) {
            return value.get(key) instanceof IntTag integer ? integer.value() : fallback;
        }

        public long getLong(String key, long fallback) {
            return value.get(key) instanceof LongTag longTag ? longTag.value() : fallback;
        }

        public byte[] getByteArray(String key) {
            return value.get(key) instanceof ByteArrayTag bytes ? bytes.value() : null;
        }

        public int[] getIntArray(String key) {
            return value.get(key) instanceof IntArrayTag ints ? ints.value() : null;
        }
    }

    record IntArrayTag(int[] value) implements NbtTag {
        @Override
        public byte id() {
            return INT_ARRAY;
        }
    }

    record LongArrayTag(long[] value) implements NbtTag {
        @Override
        public byte id() {
            return LONG_ARRAY;
        }
    }
}
