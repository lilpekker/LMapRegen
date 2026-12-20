package org.lilpekker.lmapregen.schematic;

import org.lilpekker.lmapregen.nbt.NbtFormatException;
import org.lilpekker.lmapregen.nbt.NbtTag;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SchematicFormat {

    public static final int SPONGE_VERSION = 2;
    public static final String BLOCK_ENTITY_DATA_KEY = "LMapRegenData";

    private SchematicFormat() {
    }

    public static NbtTag.CompoundTag toNbt(SchematicData data) {
        Map<String, NbtTag> root = new LinkedHashMap<>();
        root.put("Version", new NbtTag.IntTag(SPONGE_VERSION));
        root.put("DataVersion", new NbtTag.IntTag(data.dataVersion()));

        Map<String, NbtTag> metadata = new LinkedHashMap<>();
        metadata.put("Name", new NbtTag.StringTag(data.name()));
        metadata.put("Author", new NbtTag.StringTag(data.author() == null ? "" : data.author()));
        metadata.put("Date", new NbtTag.LongTag(data.createdAtEpochMillis()));
        metadata.put("WEOffsetX", new NbtTag.IntTag(0));
        metadata.put("WEOffsetY", new NbtTag.IntTag(0));
        metadata.put("WEOffsetZ", new NbtTag.IntTag(0));
        root.put("Metadata", new NbtTag.CompoundTag(metadata));

        root.put("Width", new NbtTag.ShortTag((short) data.width()));
        root.put("Height", new NbtTag.ShortTag((short) data.height()));
        root.put("Length", new NbtTag.ShortTag((short) data.length()));
        root.put("Offset", new NbtTag.IntArrayTag(new int[]{0, 0, 0}));

        Map<String, NbtTag> palette = new LinkedHashMap<>();
        String[] states = data.palette();
        for (int id = 0; id < states.length; id++) {
            palette.put(states[id], new NbtTag.IntTag(id));
        }
        root.put("PaletteMax", new NbtTag.IntTag(states.length));
        root.put("Palette", new NbtTag.CompoundTag(palette));
        root.put("BlockData", new NbtTag.ByteArrayTag(VarIntCodec.encode(data.blockIndices())));

        List<NbtTag> blockEntities = new ArrayList<>(data.blockEntities().size());
        for (BlockEntityRecord entity : data.blockEntities()) {
            Map<String, NbtTag> entry = new LinkedHashMap<>();
            entry.put("Id", new NbtTag.StringTag(entity.id()));
            entry.put("Pos", new NbtTag.IntArrayTag(new int[]{entity.x(), entity.y(), entity.z()}));
            if (entity.data().length > 0) {
                entry.put(BLOCK_ENTITY_DATA_KEY, new NbtTag.ByteArrayTag(entity.data()));
            }
            blockEntities.add(new NbtTag.CompoundTag(entry));
        }
        root.put("BlockEntities", new NbtTag.ListTag(NbtTag.COMPOUND, blockEntities));
        return new NbtTag.CompoundTag(root);
    }

    public static SchematicData fromNbt(NbtTag.CompoundTag root, int maxBlocks) throws NbtFormatException {
        if (root == null) {
            throw new NbtFormatException("Schematic verisi bos.");
        }
        int version = requireInt(root, "Version");
        if (version != SPONGE_VERSION) {
            throw new NbtFormatException("Desteklenmeyen schematic sürümü: " + version
                    + " (yalnızca Sponge v2 destekleniyor).");
        }
        int width = requireInt(root, "Width");
        int height = requireInt(root, "Height");
        int length = requireInt(root, "Length");
        if (width <= 0 || height <= 0 || length <= 0
                || width > Short.MAX_VALUE || height > Short.MAX_VALUE || length > Short.MAX_VALUE) {
            throw new NbtFormatException("Gecersiz schematic boyutlari: " + width + "x" + height + "x" + length);
        }
        long volumeLong = (long) width * height * length;
        if (volumeLong > maxBlocks || volumeLong > Integer.MAX_VALUE) {
            throw new NbtFormatException("Schematic blok sayisi izin verilen sinirin uzerinde: " + volumeLong);
        }
        int volume = (int) volumeLong;

        NbtTag.CompoundTag paletteTag = root.getCompound("Palette");
        if (paletteTag == null || paletteTag.value().isEmpty()) {
            throw new NbtFormatException("Schematic paleti eksik veya bos.");
        }
        String[] palette = new String[paletteTag.value().size()];
        boolean[] seenIds = new boolean[palette.length];
        for (Map.Entry<String, NbtTag> entry : paletteTag.value().entrySet()) {
            if (entry.getKey().isBlank()) {
                throw new NbtFormatException("Schematic paletinde bos blok durumu var.");
            }
            if (!(entry.getValue() instanceof NbtTag.IntTag idTag)) {
                throw new NbtFormatException("Schematic paletindeki id tam sayi degil.");
            }
            int id = idTag.value();
            if (id < 0 || id >= palette.length || seenIds[id]) {
                throw new NbtFormatException("Schematic paletinde gecersiz veya yinelenen id: " + id);
            }
            palette[id] = entry.getKey();
            seenIds[id] = true;
        }
        for (int id = 0; id < seenIds.length; id++) {
            if (!seenIds[id]) {
                throw new NbtFormatException("Schematic paletinde eksik id: " + id);
            }
        }

        byte[] blockData = root.getByteArray("BlockData");
        if (blockData == null) {
            throw new NbtFormatException("Schematic BlockData alani eksik.");
        }
        int[] indices;
        try {
            indices = VarIntCodec.decode(blockData, volume);
        } catch (IllegalArgumentException exception) {
            throw new NbtFormatException("Schematic blok verisi bozuk: " + exception.getMessage(), exception);
        }
        for (int index : indices) {
            if (index < 0 || index >= palette.length) {
                throw new NbtFormatException("Schematic blok verisi palet disi bir indeks iceriyor: " + index);
            }
        }

        List<BlockEntityRecord> blockEntities = readBlockEntities(root, width, height, length);
        NbtTag.CompoundTag metadata = root.getCompound("Metadata");
        String name = metadata == null ? "" : metadata.getString("Name", "");
        String author = metadata == null ? "" : metadata.getString("Author", "");
        long created = metadata == null ? 0L : metadata.getLong("Date", 0L);
        int dataVersion = root.getInt("DataVersion", 0);
        try {
            return new SchematicData(dataVersion, name, author, created, width, height, length,
                    palette, indices, blockEntities);
        } catch (IllegalArgumentException exception) {
            throw new NbtFormatException("Schematic verisi tutarsiz: " + exception.getMessage(), exception);
        }
    }

    private static List<BlockEntityRecord> readBlockEntities(NbtTag.CompoundTag root, int width, int height, int length)
            throws NbtFormatException {
        if (!root.contains("BlockEntities")) {
            return List.of();
        }
        NbtTag.ListTag list = root.getList("BlockEntities");
        if (list == null) {
            throw new NbtFormatException("Schematic BlockEntities alani liste degil.");
        }
        if (list.value().isEmpty()) {
            return List.of();
        }
        List<BlockEntityRecord> result = new ArrayList<>(list.value().size());
        Set<Integer> positions = new HashSet<>();
        for (NbtTag element : list.value()) {
            if (!(element instanceof NbtTag.CompoundTag entry)) {
                throw new NbtFormatException("BlockEntities listesi compound olmayan eleman iceriyor.");
            }
            String id = entry.getString("Id", "");
            if (id.isBlank()) {
                throw new NbtFormatException("Block entity kaydinda Id eksik.");
            }
            int[] pos = entry.getIntArray("Pos");
            if (pos == null || pos.length != 3) {
                throw new NbtFormatException("Block entity kaydinda Pos alani gecersiz: " + id);
            }
            int x = pos[0];
            int y = pos[1];
            int z = pos[2];
            if (x < 0 || x >= width || y < 0 || y >= height || z < 0 || z >= length) {
                throw new NbtFormatException("Block entity koordinati sinirlar disinda: " + id);
            }
            int positionKey = (y * length + z) * width + x;
            if (!positions.add(positionKey)) {
                throw new NbtFormatException("Ayni konumda birden fazla block entity kaydi var.");
            }
            byte[] customData = entry.getByteArray(BLOCK_ENTITY_DATA_KEY);
            result.add(new BlockEntityRecord(id, x, y, z, customData == null ? new byte[0] : customData));
        }
        return result;
    }

    private static int requireInt(NbtTag.CompoundTag root, String key) throws NbtFormatException {
        return switch (root.get(key)) {
            case NbtTag.IntTag value -> value.value();
            case NbtTag.ShortTag value -> value.value();
            case NbtTag.ByteTag value -> value.value();
            case NbtTag.LongTag value -> {
                if (value.value() < Integer.MIN_VALUE || value.value() > Integer.MAX_VALUE) {
                    yield throwInvalid(key);
                }
                yield (int) value.value();
            }
            case null, default -> throw new NbtFormatException("Schematic alani eksik veya sayisal degil: " + key);
        };
    }

    private static int throwInvalid(String key) throws NbtFormatException {
        throw new NbtFormatException("Schematic alani gecerli bir tam sayi degil: " + key);
    }
}
