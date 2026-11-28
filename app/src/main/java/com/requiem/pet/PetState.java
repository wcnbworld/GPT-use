package com.requiem.pet;

/** Platform-independent pet state; timestamps are injected to make timers testable. */
public final class PetState {
    public int hunger = 78, energy = 86, mood = 92;
    public long interactions, companionSeconds, focusSeconds, lastTick;
    public long focusDeadline, focusRemaining, focusDuration;
    public String action = "idle";
    public long actionUntil;

    private static int clamp(int value) { return Math.max(0, Math.min(100, value)); }

    public boolean tick(long now, boolean companionActive) {
        if (lastTick == 0 || now < lastTick) lastTick = now;
        long elapsed = Math.max(0, now - lastTick);
        long minutes = elapsed / 60_000;
        if (minutes > 0) {
            // Catch up after returning, but do not punish a long absence excessively.
            int steps = (int) Math.min(60, minutes);
            hunger = clamp(hunger - steps);
            mood = clamp(mood - steps);
            energy = clamp(energy + ("sleep".equals(action) ? steps * 3 : -steps));
            if (companionActive) companionSeconds += minutes * 60;
            lastTick += minutes * 60_000;
        }
        if (actionUntil > 0 && now >= actionUntil) {
            action = "idle";
            actionUntil = 0;
        }
        if (focusDeadline > 0 && now >= focusDeadline) {
            focusSeconds += focusRemaining / 1000;
            focusDeadline = 0;
            focusRemaining = 0;
            mood = clamp(mood + 8);
            return true;
        }
        return false;
    }

    public void interact(String kind, long now) {
        switch (kind) {
            case "feed": hunger = clamp(hunger + 16); mood = clamp(mood + 3); break;
            case "touch": mood = clamp(mood + 6); break;
            case "sleep": break;
            case "wake": kind = "idle"; break;
            case "walk": energy = clamp(energy - 3); mood = clamp(mood + 4); break;
            case "happy": mood = clamp(mood + 4); break;
            default: return;
        }
        interactions++;
        action = kind;
        actionUntil = ("sleep".equals(kind) || "idle".equals(kind)) ? 0 : now + 4500;
    }

    public void startFocus(int minutes, long now) {
        if (focusDeadline > 0 || focusRemaining > 0) return;
        focusRemaining = Math.max(1, Math.min(120, minutes)) * 60_000L;
        focusDuration = focusRemaining;
        focusDeadline = now + focusRemaining;
    }
    public void pauseFocus(long now) {
        if (focusDeadline == 0) return;
        long left = Math.max(0, focusDeadline - now);
        focusSeconds += Math.max(0, focusRemaining - left) / 1000;
        focusRemaining = left;
        focusDeadline = 0;
    }
    public void resumeFocus(long now) {
        if (focusDeadline == 0 && focusRemaining > 0) focusDeadline = now + focusRemaining;
    }
    public void cancelFocus(long now) {
        pauseFocus(now);
        focusRemaining = 0;
    }
    public long remaining(long now) {
        return focusDeadline > 0 ? Math.max(0, focusDeadline - now) : focusRemaining;
    }
}
