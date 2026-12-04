package com.troncalpathfinder.core;

/** Estimates remaining travel time in seconds between graph node indices. */
@FunctionalInterface
public interface Heuristic {
    int estimateSeconds(int node, int goal);
}
