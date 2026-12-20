package org.lilpekker.lmapregen.selection;

import java.util.UUID;

public final class Selection {

    private SelectionPoint pos1;
    private SelectionPoint pos2;

    public boolean setPos1(SelectionPoint point) {
        boolean resetOther = pos2 != null && !pos2.worldId().equals(point.worldId());
        if (resetOther) {
            pos2 = null;
        }
        pos1 = point;
        return resetOther;
    }

    public boolean setPos2(SelectionPoint point) {
        boolean resetOther = pos1 != null && !pos1.worldId().equals(point.worldId());
        if (resetOther) {
            pos1 = null;
        }
        pos2 = point;
        return resetOther;
    }

    public SelectionPoint pos1() {
        return pos1;
    }

    public SelectionPoint pos2() {
        return pos2;
    }

    public boolean hasAnyPoint() {
        return pos1 != null || pos2 != null;
    }

    public boolean isComplete() {
        return pos1 != null && pos2 != null;
    }

    public UUID worldId() {
        if (pos1 != null) {
            return pos1.worldId();
        }
        return pos2 == null ? null : pos2.worldId();
    }

    public String worldName() {
        if (pos1 != null) {
            return pos1.worldName();
        }
        return pos2 == null ? null : pos2.worldName();
    }

    public int minX() {
        return Math.min(pos1.x(), pos2.x());
    }

    public int minY() {
        return Math.min(pos1.y(), pos2.y());
    }

    public int minZ() {
        return Math.min(pos1.z(), pos2.z());
    }

    public int maxX() {
        return Math.max(pos1.x(), pos2.x());
    }

    public int maxY() {
        return Math.max(pos1.y(), pos2.y());
    }

    public int maxZ() {
        return Math.max(pos1.z(), pos2.z());
    }

    public int width() {
        return maxX() - minX() + 1;
    }

    public int height() {
        return maxY() - minY() + 1;
    }

    public int length() {
        return maxZ() - minZ() + 1;
    }

    public long volume() {
        return (long) width() * height() * length();
    }
}
