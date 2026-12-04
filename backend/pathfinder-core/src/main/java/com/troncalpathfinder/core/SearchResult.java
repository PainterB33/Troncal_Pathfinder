package com.troncalpathfinder.core;

/** Common result shape; path and expanded contain graph node indices. */
public record SearchResult(SearchStatus status, int[] path, int totalSeconds,
                           int[] expanded, long computeNanos) {
    public SearchResult {
        if (status == null) throw new NullPointerException("status");
        path = path == null ? new int[0] : path.clone();
        expanded = expanded == null ? new int[0] : expanded.clone();
        if (totalSeconds < 0 || computeNanos < 0) {
            throw new IllegalArgumentException("Result metrics cannot be negative");
        }
        if ((status == SearchStatus.FOUND || status == SearchStatus.ALREADY_THERE) && path.length == 0) {
            throw new IllegalArgumentException("A successful result must contain a path");
        }
        if ((status == SearchStatus.NO_ROUTE || status == SearchStatus.ENDPOINT_CLOSED)
                && path.length != 0) {
            throw new IllegalArgumentException("An unsuccessful result cannot contain a path");
        }
    }

    @Override public int[] path() { return path.clone(); }
    @Override public int[] expanded() { return expanded.clone(); }
    public boolean found() { return status == SearchStatus.FOUND || status == SearchStatus.ALREADY_THERE; }
}
