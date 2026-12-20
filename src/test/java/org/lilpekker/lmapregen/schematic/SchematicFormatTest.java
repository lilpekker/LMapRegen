package org.lilpekker.lmapregen.schematic;

import org.junit.jupiter.api.Test;
import org.lilpekker.lmapregen.nbt.NbtFormatException;
import org.lilpekker.lmapregen.nbt.NbtIO;
import org.lilpekker.lmapregen.nbt.NbtTag;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.io.TempDir;

class SchematicFormatTest {

    @TempDir
    Path tempDir;

    private static SchematicData sampleData() {
        int width = 2;
        int height = 2;
        int length = 3;
        int volume = width * height * length;
        int[] indices = new int[volume];
        for (int i = 0; i < volume; i++) {
            indices[i] = i % 3;
        }
        return new SchematicData(
                4189,
                "ornek",
                "lilpekker",
                1_700_000_000_000L,
                width, height, length,
                new String[]{"minecraft:stone", "minecraft:oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]",
                        "minecraft:chest[facing=north,type=single,waterlogged=false]"},
                indices,
                List.of(new BlockEntityRecord("minecraft:chest", 1, 1, 2, new byte[]{9, 8, 7})));
    }

    @Test
    void roundTripsThroughNbtAndGzip() throws IOException {
        SchematicData original = sampleData();
        NbtTag.CompoundTag root = SchematicFormat.toNbt(original);

        assertEquals(2, root.getInt("Version", -1));
        assertEquals(4189, root.getInt("DataVersion", -1));
        assertEquals(3, root.getInt("PaletteMax", -1));
        assertEquals("ornek", root.getCompound("Metadata").getString("Name", ""));

        Path file = tempDir.resolve("ornek.schem");
        NbtIO.writeGzip(file, root);
        NbtTag.CompoundTag reread = NbtIO.readGzip(file, 1024 * 1024, 1024 * 1024);
        SchematicData decoded = SchematicFormat.fromNbt(reread, 1000);

        assertEquals(original.dataVersion(), decoded.dataVersion());
        assertEquals(original.name(), decoded.name());
        assertEquals(original.author(), decoded.author());
        assertEquals(original.createdAtEpochMillis(), decoded.createdAtEpochMillis());
        assertEquals(original.width(), decoded.width());
        assertEquals(original.height(), decoded.height());
        assertEquals(original.length(), decoded.length());
        assertEquals(original.palette().length, decoded.palette().length);
        for (int i = 0; i < original.palette().length; i++) {
            assertEquals(original.palette()[i], decoded.palette()[i]);
        }
        assertEquals(original.blockIndices().length, decoded.blockIndices().length);
        for (int i = 0; i < original.blockIndices().length; i++) {
            assertEquals(original.blockIndices()[i], decoded.blockIndices()[i]);
        }
        assertEquals(1, decoded.blockEntities().size());
        BlockEntityRecord record = decoded.blockEntities().getFirst();
        assertEquals("minecraft:chest", record.id());
        assertEquals(1, record.x());
        assertEquals(1, record.y());
        assertEquals(2, record.z());
        assertEquals(3, record.data().length);
    }

    @Test
    void preservesStandardSpongeKeysForWorldEdit() {
        NbtTag.CompoundTag root = SchematicFormat.toNbt(sampleData());
        for (String key : List.of("Version", "DataVersion", "Metadata", "Width", "Height", "Length",
                "Offset", "PaletteMax", "Palette", "BlockData", "BlockEntities")) {
            assertTrue(root.contains(key), "Eksik Sponge anahtari: " + key);
        }
        NbtTag.ListTag entities = root.getList("BlockEntities");
        NbtTag.CompoundTag entity = (NbtTag.CompoundTag) entities.value().getFirst();
        assertTrue(entity.contains("Id"));
        assertTrue(entity.contains("Pos"));
        assertTrue(entity.contains(SchematicFormat.BLOCK_ENTITY_DATA_KEY));
    }

    @Test
    void rejectsUnsupportedVersionAndBadDimensions() {
        NbtTag.CompoundTag root = SchematicFormat.toNbt(sampleData());

        Map<String, NbtTag> version3 = new LinkedHashMap<>(root.value());
        version3.put("Version", new NbtTag.IntTag(3));
        NbtFormatException versionError = assertThrows(NbtFormatException.class,
                () -> SchematicFormat.fromNbt(new NbtTag.CompoundTag(version3), 1000));
        assertTrue(versionError.getMessage().contains("sürümü"));

        Map<String, NbtTag> tooBig = new LinkedHashMap<>(root.value());
        tooBig.put("Width", new NbtTag.ShortTag((short) 100));
        assertThrows(NbtFormatException.class,
                () -> SchematicFormat.fromNbt(new NbtTag.CompoundTag(tooBig), 1000));

        Map<String, NbtTag> negative = new LinkedHashMap<>(root.value());
        negative.put("Height", new NbtTag.ShortTag((short) 0));
        assertThrows(NbtFormatException.class,
                () -> SchematicFormat.fromNbt(new NbtTag.CompoundTag(negative), 1000));
    }

    @Test
    void rejectsCorruptPaletteAndBlockData() {
        NbtTag.CompoundTag root = SchematicFormat.toNbt(sampleData());

        Map<String, NbtTag> missingPalette = new LinkedHashMap<>(root.value());
        missingPalette.remove("Palette");
        assertThrows(NbtFormatException.class,
                () -> SchematicFormat.fromNbt(new NbtTag.CompoundTag(missingPalette), 1000));

        Map<String, NbtTag> duplicatePaletteId = new LinkedHashMap<>(root.value());
        Map<String, NbtTag> palette = new LinkedHashMap<>();
        palette.put("minecraft:stone", new NbtTag.IntTag(0));
        palette.put("minecraft:dirt", new NbtTag.IntTag(0));
        duplicatePaletteId.put("Palette", new NbtTag.CompoundTag(palette));
        assertThrows(NbtFormatException.class,
                () -> SchematicFormat.fromNbt(new NbtTag.CompoundTag(duplicatePaletteId), 1000));

        Map<String, NbtTag> badBlockData = new LinkedHashMap<>(root.value());
        badBlockData.put("BlockData", new NbtTag.ByteArrayTag(new byte[]{0, 1}));
        assertThrows(NbtFormatException.class,
                () -> SchematicFormat.fromNbt(new NbtTag.CompoundTag(badBlockData), 1000));
    }

    @Test
    void rejectsBlockEntityOutsideBounds() {
        SchematicData data = new SchematicData(4189, "x", "a", 0L, 1, 1, 1,
                new String[]{"minecraft:stone"}, new int[]{0}, List.of());
        NbtTag.CompoundTag root = SchematicFormat.toNbt(data);
        Map<String, NbtTag> entry = new LinkedHashMap<>();
        entry.put("Id", new NbtTag.StringTag("minecraft:chest"));
        entry.put("Pos", new NbtTag.IntArrayTag(new int[]{0, 1, 0}));
        Map<String, NbtTag> withEntity = new LinkedHashMap<>(root.value());
        withEntity.put("BlockEntities", new NbtTag.ListTag(NbtTag.COMPOUND,
                List.of(new NbtTag.CompoundTag(entry))));
        assertThrows(NbtFormatException.class,
                () -> SchematicFormat.fromNbt(new NbtTag.CompoundTag(withEntity), 1000));
    }
}
