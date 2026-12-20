package org.lilpekker.lmapregen.operation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationGuardTest {

    @Test
    void blocksConcurrentOperationsOnSameName() {
        OperationGuard guard = new OperationGuard();
        assertTrue(guard.tryStartRegeneration("spawn"));
        assertFalse(guard.tryStartRegeneration("spawn"));
        assertFalse(guard.tryStartCapture("spawn"));
        assertFalse(guard.tryStartMutation("spawn"));
        assertTrue(guard.isBusy("spawn"));
        assertTrue(guard.isRegenerating("spawn"));
        assertTrue(guard.tryStartCapture("diger"));

        guard.finishRegeneration("spawn");
        assertFalse(guard.isBusy("spawn"));
        assertTrue(guard.tryStartCapture("spawn"));
    }

    @Test
    void handoffKeepsNameReservedWithoutGap() {
        OperationGuard guard = new OperationGuard();
        assertTrue(guard.tryStartCapture("arena"));
        assertTrue(guard.handoffCaptureToMutation("arena"));
        assertFalse(guard.tryStartCapture("arena"));
        assertFalse(guard.tryStartRegeneration("arena"));
        assertFalse(guard.tryStartMutation("arena"));
        assertTrue(guard.isBusy("arena"));

        guard.finishMutation("arena");
        assertFalse(guard.isBusy("arena"));
        assertFalse(guard.handoffCaptureToMutation("arena"));
    }

    @Test
    void clearReleasesEverything() {
        OperationGuard guard = new OperationGuard();
        assertTrue(guard.tryStartRegeneration("a"));
        assertTrue(guard.tryStartCapture("b"));
        assertTrue(guard.tryStartMutation("c"));
        guard.clear();
        assertFalse(guard.isBusy("a"));
        assertFalse(guard.isBusy("b"));
        assertFalse(guard.isBusy("c"));
    }
}
