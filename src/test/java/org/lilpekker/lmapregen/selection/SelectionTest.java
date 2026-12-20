package org.lilpekker.lmapregen.selection;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SelectionTest {

    private static final UUID WORLD_A = UUID.randomUUID();
    private static final UUID WORLD_B = UUID.randomUUID();

    @Test
    void normalizesCornersRegardlessOfClickOrder() {
        Selection selection = new Selection();
        assertFalse(selection.setPos1(new SelectionPoint(WORLD_A, "world", 10, 70, -5)));
        assertFalse(selection.setPos2(new SelectionPoint(WORLD_A, "world", -3, 64, 8)));
        assertTrue(selection.isComplete());
        assertEquals(-3, selection.minX());
        assertEquals(10, selection.maxX());
        assertEquals(64, selection.minY());
        assertEquals(70, selection.maxY());
        assertEquals(-5, selection.minZ());
        assertEquals(8, selection.maxZ());
        assertEquals(14, selection.width());
        assertEquals(7, selection.height());
        assertEquals(14, selection.length());
        assertEquals(14L * 7L * 14L, selection.volume());
    }

    @Test
    void resetsOppositeCornerWhenWorldChanges() {
        Selection selection = new Selection();
        selection.setPos1(new SelectionPoint(WORLD_A, "world", 0, 64, 0));
        selection.setPos2(new SelectionPoint(WORLD_A, "world", 5, 70, 5));

        assertTrue(selection.setPos1(new SelectionPoint(WORLD_B, "nether", 1, 64, 1)));
        assertNull(selection.pos2());
        assertEquals(WORLD_B, selection.worldId());
        assertEquals("nether", selection.worldName());
        assertFalse(selection.isComplete());
        assertTrue(selection.hasAnyPoint());

        assertFalse(selection.setPos2(new SelectionPoint(WORLD_B, "nether", 4, 70, 4)));
        assertNotNull(selection.pos1());
        assertTrue(selection.isComplete());
    }

    @Test
    void selectionManagerTracksPlayersSeparately() {
        SelectionManager manager = new SelectionManager();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        manager.select(first, new SelectionPoint(WORLD_A, "world", 0, 0, 0), SelectionManager.Corner.POS1);
        assertNotNull(manager.get(first));
        assertNull(manager.get(second));

        manager.select(second, new SelectionPoint(WORLD_A, "world", 1, 1, 1), SelectionManager.Corner.POS2);
        manager.remove(first);
        assertNull(manager.get(first));
        assertNotNull(manager.get(second));
        manager.clear();
        assertNull(manager.get(second));
    }
}
