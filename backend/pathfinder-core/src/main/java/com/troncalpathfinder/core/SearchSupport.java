package com.troncalpathfinder.core;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;

final class SearchSupport {
    private SearchSupport() { }

    /** Closed stations may be crossed on RIDE edges but never on TRANSFER edges. */
    static boolean edgeAllowed(Graph graph, int edge, int from, int to, BitSet blocked) {
        return graph.kindAt(edge) != EdgeKind.TRANSFER || (!blocked.get(from) && !blocked.get(to));
    }

    static void validateQuery(Graph graph, int start, int goal, SearchOptions options) {
        if (graph == null) throw new NullPointerException("graph");
        if (options == null) throw new NullPointerException("options");
        if (start < 0 || start >= graph.nodeCount() || goal < 0 || goal >= graph.nodeCount()) {
            throw new IndexOutOfBoundsException("Start and goal must be graph node indices");
        }
    }

    static int[] reconstruct(int[] parent, int start, int goal) {
        ArrayList<Integer> reversed = new ArrayList<>();
        for (int node = goal; node != -1; node = parent[node]) {
            reversed.add(node);
            if (node == start) break;
        }
        if (reversed.get(reversed.size() - 1) != start) {
            throw new IllegalStateException("Goal has no parent chain from start");
        }
        Collections.reverse(reversed);
        return toArray(reversed);
    }

    static int pathCost(Graph graph, int[] path, int transferPenaltySeconds) {
        long total = 0;
        for (int i = 1; i < path.length; i++) {
            int from = path[i - 1];
            int to = path[i];
            boolean found = false;
            for (int edge = graph.firstEdge(from); edge < graph.edgeLimit(from); edge++) {
                if (graph.targetAt(edge) == to) {
                    total += graph.baseSecondsAt(edge);
                    if (graph.kindAt(edge) == EdgeKind.TRANSFER) total += transferPenaltySeconds;
                    found = true;
                    break;
                }
            }
            if (!found) throw new IllegalStateException("Path contains a missing graph edge");
        }
        if (total > Integer.MAX_VALUE) throw new ArithmeticException("Path cost exceeds integer seconds range");
        return (int) total;
    }

    static int[] toArray(Iterable<Integer> values) {
        ArrayList<Integer> list = new ArrayList<>();
        values.forEach(list::add);
        return toArray(list);
    }

    private static int[] toArray(ArrayList<Integer> values) {
        int[] result = new int[values.size()];
        for (int i = 0; i < result.length; i++) result[i] = values.get(i);
        return result;
    }

    static SearchResult result(SearchStatus status, int[] path, int seconds,
                               int[] expanded, long startedNanos) {
        return new SearchResult(status, path, seconds, expanded, System.nanoTime() - startedNanos);
    }
}
