package org.lilpekker.lmapregen.schematic;

public record BlockEntityRecord(String id, int x, int y, int z, byte[] data) {

    public BlockEntityRecord {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Block entity id bos olamaz.");
        }
        data = data == null ? new byte[0] : data;
    }
}
