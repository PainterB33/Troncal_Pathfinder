package com.troncalpathfinder.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mutable construction helper; {@link #build()} returns an independent immutable graph. */
public final class GraphBuilder {
    private final Map<Integer, Node> nodes = new HashMap<>();
    private final Map<Long, Edge> edges = new HashMap<>();

    public GraphBuilder addNode(int stationId, double latitude, double longitude) {
        if (stationId <= 0) throw new IllegalArgumentException("Station id must be positive");
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Invalid coordinates");
        }
        if (nodes.putIfAbsent(stationId, new Node(stationId, latitude, longitude)) != null) {
            throw new IllegalArgumentException("Duplicate station id: " + stationId);
        }
        return this;
    }

    /** Adds an undirected edge. Weights are the base seconds, excluding query transfer penalty. */
    public GraphBuilder addEdge(int fromStationId, int toStationId, EdgeKind kind, int baseSeconds) {
        if (fromStationId == toStationId) throw new IllegalArgumentException("Self edges are not allowed");
        if (baseSeconds <= 0) throw new IllegalArgumentException("Edge weight must be positive");
        if (kind == null) throw new NullPointerException("kind");
        int low = Math.min(fromStationId, toStationId);
        int high = Math.max(fromStationId, toStationId);
        long key = (((long) low) << 32) | (high & 0xffffffffL);
        if (edges.putIfAbsent(key, new Edge(low, high, kind, baseSeconds)) != null) {
            throw new IllegalArgumentException("Duplicate edge: " + low + "-" + high);
        }
        return this;
    }

    public Graph build() {
        List<Node> orderedNodes = nodes.values().stream()
                .sorted(Comparator.comparingInt(Node::id)).toList();
        int n = orderedNodes.size();
        Map<Integer, Integer> indices = new HashMap<>();
        int[] ids = new int[n];
        double[] lat = new double[n];
        double[] lon = new double[n];
        for (int i = 0; i < n; i++) {
            Node node = orderedNodes.get(i);
            ids[i] = node.id;
            lat[i] = node.latitude;
            lon[i] = node.longitude;
            indices.put(node.id, i);
        }

        List<List<Arc>> adjacency = new ArrayList<>(n);
        for (int i = 0; i < n; i++) adjacency.add(new ArrayList<>());
        for (Edge edge : edges.values()) {
            Integer from = indices.get(edge.fromId);
            Integer to = indices.get(edge.toId);
            if (from == null || to == null) throw new IllegalStateException("Edge references an unknown station");
            adjacency.get(from).add(new Arc(to, edge.kind, edge.baseSeconds));
            adjacency.get(to).add(new Arc(from, edge.kind, edge.baseSeconds));
        }

        int[] offset = new int[n + 1];
        for (int i = 0; i < n; i++) {
            adjacency.get(i).sort(Comparator.comparingInt(Arc::target));
            offset[i + 1] = Math.addExact(offset[i], adjacency.get(i).size());
        }
        int[] target = new int[offset[n]];
        int[] seconds = new int[target.length];
        byte[] kind = new byte[target.length];
        int cursor = 0;
        for (List<Arc> arcs : adjacency) {
            for (Arc arc : arcs) {
                target[cursor] = arc.target;
                seconds[cursor] = arc.baseSeconds;
                kind[cursor] = arc.kind.code();
                cursor++;
            }
        }
        return new Graph(ids, lat, lon, offset, target, seconds, kind);
    }

    private record Node(int id, double latitude, double longitude) { }
    private record Edge(int fromId, int toId, EdgeKind kind, int baseSeconds) { }
    private record Arc(int target, EdgeKind kind, int baseSeconds) { }
}
