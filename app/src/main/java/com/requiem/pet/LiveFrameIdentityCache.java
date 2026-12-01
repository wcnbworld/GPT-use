package com.requiem.pet;

import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

/** Cache full-frame verification without retaining frames or trusting mutable identities. */
final class LiveFrameIdentityCache<T> {
    private final WeakHashMap<T, Match> matches = new WeakHashMap<>();
    private static final class Match {
        final int generation;
        final boolean equal;
        Match(int generation, boolean equal) { this.generation = generation; this.equal = equal; }
    }
    boolean matches(T frame, int generation, BooleanSupplier verifyFullFrame) {
        Match previous = matches.get(frame);
        if (previous != null && previous.generation == generation) return previous.equal;
        boolean equal = verifyFullFrame.getAsBoolean();
        matches.put(frame, new Match(generation, equal));
        return equal;
    }
    void clear() { matches.clear(); }
}
