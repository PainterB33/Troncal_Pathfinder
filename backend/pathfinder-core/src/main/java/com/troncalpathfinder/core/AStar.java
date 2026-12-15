package com.troncalpathfinder.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.PriorityQueue;

/** A* shortest path search. Improved nodes are reinserted so admissible inconsistent heuristics work. */
public final class AStar {
    public SearchResult search(Graph graph, int start, int goal, SearchOptions options,
                               Heuristic heuristic) {
        SearchSupport.validateQuery(graph, start, goal, options);
        if (heuristic == null) throw new NullPointerException("heuristic");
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
        int[] estimates = new int[n];
        Arrays.fill(estimates, -1);

        long[] distance = new long[n];
        Arrays.fill(distance, Long.MAX_VALUE);
        int[] parent = new int[n];
        Arrays.fill(parent, -1);
        boolean[] expandedOnce = new boolean[n];
        ArrayList<Integer> expanded = new ArrayList<>();
        BitSet blocked = options.blocked();
        PriorityQueue<Long> frontier = new PriorityQueue<>();
        distance[start] = 0;
        frontier.add(pack(estimate(estimates, heuristic, start, goal), start));

        while (!frontier.isEmpty()) {
            long entry = frontier.remove();
            int node = (int) entry;
            long priority = entry >>> 32;
            long currentPriority = distance[node] + estimates[node];
            if (priority != currentPriority) continue;
            if (!expandedOnce[node]) {
                expandedOnce[node] = true;
                expanded.add(node);
            }
            if (node == goal) {
                int[] path = SearchSupport.reconstruct(parent, start, goal);
                int totalSeconds = SearchSupport.pathCost(graph, path, options.transferPenaltySeconds());
                return SearchSupport.result(SearchStatus.FOUND, path, totalSeconds,
                        SearchSupport.toArray(expanded), started);
            }

            long cost = distance[node];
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
                    frontier.add(pack(candidate + estimate(estimates, heuristic, neighbor, goal), neighbor));
                }
            }
        }
        return SearchSupport.result(SearchStatus.NO_ROUTE, new int[0], 0,
                SearchSupport.toArray(expanded), started);
    }

    private static int estimate(int[] estimates, Heuristic heuristic, int node, int goal) {
        int value = estimates[node];
        if (value < 0) {
            value = heuristic.estimateSeconds(node, goal);
            if (value < 0) {
                throw new IllegalArgumentException("Heuristic estimates cannot be negative");
            }
            if (node == goal && value != 0) {
                throw new IllegalArgumentException("Heuristic estimate at the goal must be zero");
            }
            estimates[node] = value;
        }
        return value;
    }

    private static long pack(long priority, int node) {
        if (priority > Integer.MAX_VALUE) {
            throw new ArithmeticException("Search priority exceeds the supported integer seconds range");
        }
        return (priority << 32) | (node & 0xffffffffL);
    }
}
