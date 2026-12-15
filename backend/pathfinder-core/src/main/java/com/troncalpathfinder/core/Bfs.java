package com.troncalpathfinder.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;

/** Breadth-first search minimizing the number of ride and transfer edges. */
public final class Bfs {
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
        int[] parent = new int[n];
        Arrays.fill(parent, -1);
        boolean[] visited = new boolean[n];
        int[] queue = new int[n];
        int head = 0;
        int tail = 0;
        queue[tail++] = start;
        visited[start] = true;
        ArrayList<Integer> expanded = new ArrayList<>();
        BitSet blocked = options.blocked();

        while (head < tail) {
            int node = queue[head++];
            expanded.add(node);
            if (node == goal) {
                int[] path = SearchSupport.reconstruct(parent, start, goal);
                int cost = SearchSupport.pathCost(graph, path, options.transferPenaltySeconds());
                return SearchSupport.result(SearchStatus.FOUND, path, cost,
                        SearchSupport.toArray(expanded), started);
            }
            for (int edge = graph.firstEdge(node); edge < graph.edgeLimit(node); edge++) {
                int neighbor = graph.targetAt(edge);
                if (!visited[neighbor] && SearchSupport.edgeAllowed(graph, edge, node, neighbor, blocked)) {
                    visited[neighbor] = true;
                    parent[neighbor] = node;
                    queue[tail++] = neighbor;
                }
            }
        }
        return SearchSupport.result(SearchStatus.NO_ROUTE, new int[0], 0,
                SearchSupport.toArray(expanded), started);
    }
}
