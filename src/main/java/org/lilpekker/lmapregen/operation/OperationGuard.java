package org.lilpekker.lmapregen.operation;

import java.util.HashSet;
import java.util.Set;

public final class OperationGuard {

    private final Set<String> regenerating = new HashSet<>();
    private final Set<String> capturing = new HashSet<>();
    private final Set<String> mutating = new HashSet<>();

    public synchronized boolean tryStartRegeneration(String name) {
        if (isBusyLocked(name)) {
            return false;
        }
        regenerating.add(name);
        return true;
    }

    public synchronized void finishRegeneration(String name) {
        regenerating.remove(name);
    }

    public synchronized boolean tryStartCapture(String name) {
        if (isBusyLocked(name)) {
            return false;
        }
        capturing.add(name);
        return true;
    }

    public synchronized boolean handoffCaptureToMutation(String name) {
        if (!capturing.remove(name)) {
            return false;
        }
        mutating.add(name);
        return true;
    }

    public synchronized void finishCapture(String name) {
        capturing.remove(name);
    }

    public synchronized boolean tryStartMutation(String name) {
        if (isBusyLocked(name)) {
            return false;
        }
        mutating.add(name);
        return true;
    }

    public synchronized void finishMutation(String name) {
        mutating.remove(name);
    }

    public synchronized boolean isBusy(String name) {
        return isBusyLocked(name);
    }

    public synchronized boolean isRegenerating(String name) {
        return regenerating.contains(name);
    }

    public synchronized void clear() {
        regenerating.clear();
        capturing.clear();
        mutating.clear();
    }

    private boolean isBusyLocked(String name) {
        return regenerating.contains(name) || capturing.contains(name) || mutating.contains(name);
    }
}
