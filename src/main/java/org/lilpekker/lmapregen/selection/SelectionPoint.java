package org.lilpekker.lmapregen.selection;

import java.util.UUID;

public record SelectionPoint(UUID worldId, String worldName, int x, int y, int z) {

    public String coordinates() {
        return x + ", " + y + ", " + z;
    }
}
