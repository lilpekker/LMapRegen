package org.lilpekker.lmapregen.selection;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class SelectionManager {

    private final Map<UUID, Selection> selections = new HashMap<>();

    public SelectionUpdate select(UUID playerId, SelectionPoint point, Corner corner) {
        Selection selection = selections.computeIfAbsent(playerId, ignored -> new Selection());
        boolean resetOther = corner == Corner.POS1
                ? selection.setPos1(point)
                : selection.setPos2(point);
        return new SelectionUpdate(corner, selection, resetOther);
    }

    public Selection get(UUID playerId) {
        return selections.get(playerId);
    }

    public void remove(UUID playerId) {
        selections.remove(playerId);
    }

    public void clear() {
        selections.clear();
    }

    public enum Corner {
        POS1,
        POS2
    }

    public record SelectionUpdate(Corner corner, Selection selection, boolean resetOther) {
    }
}
