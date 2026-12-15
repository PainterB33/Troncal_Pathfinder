package com.troncalpathfinder.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.PriorityQueue;

/** Dijkstra shortest path search using integer seconds and deterministic packed priorities. */
public final class Dijkstra {
    public SearchResult search(Graph graph, int start, int goal, SearchOptions options) {
        SearchSupport.validateQuery(graph, start, goal, options);
        long started = System.nanoTime();
        if (options.isBlocked(start) || options.isBlocked(goal)) {
            return SearchSupport.result(SearchStatus.ENDPOINT_CLOSED, new int[0], 0,
                    new int[0], started);
        }
        if (start == goal) {
            return SearchSupport.result(SearchStatus.ALREADY_THERE, new int[]{start}, 0,
                    new int[0], started);
        }

        int n = graph.nodeCount();
        long[] distance = new long[n];
        Arrays.fill(distance, Long.MAX_VALUE);
        int[] parent = new int[n];
        Arrays.fill(parent, -1);
        boolean[] expandedOnce = new boolean[n];
        ArrayList<Integer> expanded = new ArrayList<>();
        BitSet blocked = options.blocked();
        PriorityQueue<Long> frontier = new PriorityQueue<>();
        distance[start] = 0;
        frontier.add(pack(0, start));

        while (!frontier.isEmpty()) {
            long entry = frontier.remove();
            int node = (int) entry;
            long cost = entry >>> 32;
            if (cost != distance[node] || expandedOnce[node]) continue;
            expandedOnce[node] = true;
            expanded.add(node);
            if (node == goal) {
                int[] path = SearchSupport.reconstruct(parent, start, goal);
                int totalSeconds = SearchSupport.pathCost(graph, path, options.transferPenaltySeconds());
                return SearchSupport.result(SearchStatus.FOUND, path, totalSeconds,
                        SearchSupport.toArray(expanded), started);
            }

            for (int edge = graph.firstEdge(node); edge < graph.edgeLimit(node); edge++) {
                int neighbor = graph.targetAt(edge);
                if (!SearchSupport.edgeAllowed(graph, edge, node, neighbor, blocked)) continue;
                long weight = graph.baseSecondsAt(edge);
                if (graph.kindAt(edge) == EdgeKind.TRANSFER) {
                    weight += options.transferPenaltySeconds();
                }
                long candidate = cost + weight;
                if (candidate < distance[neighbor]) {
                    distance[neighbor] = candidate;
                    parent[neighbor] = node;
                    frontier.add(pack(candidate, neighbor));
                }
            }
        }
        return SearchSupport.result(SearchStatus.NO_ROUTE, new int[0], 0,
                SearchSupport.toArray(expanded), started);
    }

    private static long pack(long cost, int node) {
        if (cost > Integer.MAX_VALUE) {
            throw new ArithmeticException("Path cost exceeds the supported integer seconds range");
        }
        return (cost << 32) | (node & 0xffffffffL);
    }
}
