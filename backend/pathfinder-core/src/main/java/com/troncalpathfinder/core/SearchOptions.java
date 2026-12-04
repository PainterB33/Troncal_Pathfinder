package com.troncalpathfinder.core;

import java.util.BitSet;

/** Per-query controls. Blocked bits are graph node indices, not dataset station ids. */
public final class SearchOptions {
    private final BitSet blocked;
    private final int transferPenaltySeconds;

    public SearchOptions(BitSet blocked, int transferPenaltySeconds) {
        if (transferPenaltySeconds < 0) {
            throw new IllegalArgumentException("Transfer penalty cannot be negative");
        }
        this.blocked = blocked == null ? new BitSet() : (BitSet) blocked.clone();
        this.transferPenaltySeconds = transferPenaltySeconds;
    }

    public static SearchOptions defaults() { return new SearchOptions(new BitSet(), 300); }
    public BitSet blocked() { return (BitSet) blocked.clone(); }
    public boolean isBlocked(int node) { return blocked.get(node); }
    public int transferPenaltySeconds() { return transferPenaltySeconds; }
}
