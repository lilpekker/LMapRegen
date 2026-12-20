package org.lilpekker.lmapregen.schematic;

import java.util.List;

public record SchematicData(
        int dataVersion,
        String name,
        String author,
        long createdAtEpochMillis,
        int width,
        int height,
        int length,
        String[] palette,
        int[] blockIndices,
        List<BlockEntityRecord> blockEntities
) {

    public SchematicData {
        if (width <= 0 || height <= 0 || length <= 0) {
            throw new IllegalArgumentException("Schematic boyutlari pozitif olmali.");
        }
        if (width > Short.MAX_VALUE || height > Short.MAX_VALUE || length > Short.MAX_VALUE) {
            throw new IllegalArgumentException("Schematic boyutlari 32767'den buyuk olamaz.");
        }
        long volume = (long) width * height * length;
        if (volume > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Schematic blok sayisi cok buyuk.");
        }
        if (palette == null || palette.length == 0) {
            throw new IllegalArgumentException("Schematic paleti bos olamaz.");
        }
        for (String state : palette) {
            if (state == null || state.isBlank()) {
                throw new IllegalArgumentException("Schematic paletinde bos blok durumu var.");
            }
        }
        if (blockIndices == null || blockIndices.length != (int) volume) {
            throw new IllegalArgumentException("Blok verisi boyutlarla uyusmuyor.");
        }
        blockEntities = blockEntities == null ? List.of() : List.copyOf(blockEntities);
        for (BlockEntityRecord entity : blockEntities) {
            if (entity.x() < 0 || entity.x() >= width
                    || entity.y() < 0 || entity.y() >= height
                    || entity.z() < 0 || entity.z() >= length) {
                throw new IllegalArgumentException("Block entity koordinati schematic sinirlari disinda.");
            }
        }
    }

    public int totalBlocks() {
        return blockIndices.length;
    }
}
