package org.lilpekker.lmapregen.schematic;

public record SchematicMetadata(
        String name,
        String world,
        int minX, int minY, int minZ,
        int maxX, int maxY, int maxZ,
        int width, int height, int length,
        long fileSize,
        long createdAtEpochMillis,
        String author
) {

    public long totalBlocks() {
        return (long) width * height * length;
    }

    public long totalBlocksSaturated() {
        long volume = totalBlocks();
        return volume < 0 ? Long.MAX_VALUE : volume;
    }

    public boolean hasConsistentGeometry() {
        return width > 0 && height > 0 && length > 0
                && maxX >= minX && maxY >= minY && maxZ >= minZ
                && (long) maxX - minX + 1 == width
                && (long) maxY - minY + 1 == height
                && (long) maxZ - minZ + 1 == length;
    }

    public SchematicMetadata withFileSize(long newFileSize) {
        return new SchematicMetadata(name, world, minX, minY, minZ, maxX, maxY, maxZ,
                width, height, length, newFileSize, createdAtEpochMillis, author);
    }

    public int minChunkX() {
        return minX >> 4;
    }

    public int maxChunkX() {
        return maxX >> 4;
    }

    public int minChunkZ() {
        return minZ >> 4;
    }

    public int maxChunkZ() {
        return maxZ >> 4;
    }
}
