package com.troncalpathfinder.core;

import java.util.Arrays;
import java.util.OptionalInt;

/** Immutable compressed-sparse-row representation of the transit graph. */
public final class Graph {
    private final int[] ids;
    private final double[] lat;
    private final double[] lon;
    private final int[] offset;
    private final int[] target;
    private final int[] baseSeconds;
    private final byte[] kind;

    Graph(int[] ids, double[] lat, double[] lon, int[] offset, int[] target,
          int[] baseSeconds, byte[] kind) {
        this.ids = ids.clone();
        this.lat = lat.clone();
        this.lon = lon.clone();
        this.offset = offset.clone();
        this.target = target.clone();
        this.baseSeconds = baseSeconds.clone();
        this.kind = kind.clone();
        validate();
    }

    private void validate() {
        int n = ids.length;
        if (lat.length != n || lon.length != n || offset.length != n + 1
                || target.length != baseSeconds.length || target.length != kind.length) {
            throw new IllegalArgumentException("CSR arrays have inconsistent lengths");
        }
        if (offset[0] != 0 || offset[n] != target.length) {
            throw new IllegalArgumentException("Invalid CSR offsets");
        }
        for (int i = 0; i < n; i++) {
            if (ids[i] <= 0 || (i > 0 && ids[i - 1] >= ids[i])) {
                throw new IllegalArgumentException("Station ids must be positive and strictly ascending");
            }
            if (!Double.isFinite(lat[i]) || lat[i] < -90 || lat[i] > 90
                    || !Double.isFinite(lon[i]) || lon[i] < -180 || lon[i] > 180) {
                throw new IllegalArgumentException("Invalid coordinates at node " + i);
            }
            if (offset[i] > offset[i + 1] || offset[i] < 0 || offset[i + 1] > target.length) {
                throw new IllegalArgumentException("Invalid CSR offsets");
            }
            int previousTarget = -1;
            for (int edge = offset[i]; edge < offset[i + 1]; edge++) {
                if (target[edge] < 0 || target[edge] >= n || target[edge] <= previousTarget) {
                    throw new IllegalArgumentException("Neighbors must be valid and ascending");
                }
                if (baseSeconds[edge] <= 0) {
                    throw new IllegalArgumentException("Edge weights must be positive seconds");
                }
                EdgeKind.fromCode(kind[edge]);
                previousTarget = target[edge];
            }
        }
    }

    public int nodeCount() { return ids.length; }
    public int edgeCount() { return target.length; }
    public int idAt(int node) { checkNode(node); return ids[node]; }
    public double latitudeAt(int node) { checkNode(node); return lat[node]; }
    public double longitudeAt(int node) { checkNode(node); return lon[node]; }
    public int firstEdge(int node) { checkNode(node); return offset[node]; }
    public int edgeLimit(int node) { checkNode(node); return offset[node + 1]; }
    public int targetAt(int edge) { checkEdge(edge); return target[edge]; }
    public int baseSecondsAt(int edge) { checkEdge(edge); return baseSeconds[edge]; }
    public EdgeKind kindAt(int edge) { checkEdge(edge); return EdgeKind.fromCode(kind[edge]); }

    /** Returns the node index for a dataset station id, or empty if absent. */
    public OptionalInt indexOfId(int stationId) {
        int index = Arrays.binarySearch(ids, stationId);
        return index < 0 ? OptionalInt.empty() : OptionalInt.of(index);
    }

    private void checkNode(int node) {
        if (node < 0 || node >= ids.length) throw new IndexOutOfBoundsException("node: " + node);
    }

    private void checkEdge(int edge) {
        if (edge < 0 || edge >= target.length) throw new IndexOutOfBoundsException("edge: " + edge);
    }
}
