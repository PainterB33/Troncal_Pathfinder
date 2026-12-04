package com.troncalpathfinder.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.BitSet;
import org.junit.jupiter.api.Test;

class SearchAlgorithmsTest {
    private final Bfs bfs = new Bfs();
    private final Dijkstra dijkstra = new Dijkstra();

    @Test
    void graphT1MatchesKnownBreadthFirstAndDijkstraResults() {
        Graph graph = graphT1();
        SearchOptions options = new SearchOptions(new BitSet(), 300);

        SearchResult breadthFirst = bfs.search(graph, 0, 4, options);
        assertEquals(SearchStatus.FOUND, breadthFirst.status());
        assertArrayEquals(new int[]{0, 5, 4}, breadthFirst.path());
        assertEquals(400, breadthFirst.totalSeconds());
        assertArrayEquals(new int[]{0, 1, 5, 2, 4}, breadthFirst.expanded());

        SearchResult shortest = dijkstra.search(graph, 0, 4, options);
        assertEquals(SearchStatus.FOUND, shortest.status());
        assertArrayEquals(new int[]{0, 1, 2, 3, 4}, shortest.path());
        assertEquals(240, shortest.totalSeconds());
        assertArrayEquals(new int[]{0, 1, 2, 3, 5, 4}, shortest.expanded());
    }

    @Test
    void graphT2AppliesTransferPenaltyAndClosures() {
        Graph graph = graphT2();
        SearchOptions normalPenalty = new SearchOptions(new BitSet(), 300);
        SearchResult shortest = dijkstra.search(graph, 0, 3, normalPenalty);
        assertArrayEquals(new int[]{0, 1, 2, 3}, shortest.path());
        assertEquals(620, shortest.totalSeconds());
        assertArrayEquals(new int[]{0, 3}, bfs.search(graph, 0, 3, normalPenalty).path());
        assertEquals(900, bfs.search(graph, 0, 3, normalPenalty).totalSeconds());

        SearchOptions highPenalty = new SearchOptions(new BitSet(), 1000);
        assertArrayEquals(new int[]{0, 3}, dijkstra.search(graph, 0, 3, highPenalty).path());
        assertEquals(900, dijkstra.search(graph, 0, 3, highPenalty).totalSeconds());

        BitSet blockedQ = new BitSet();
        blockedQ.set(1);
        SearchOptions closedQ = new SearchOptions(blockedQ, 300);
        assertArrayEquals(new int[]{0, 3}, dijkstra.search(graph, 0, 3, closedQ).path());
        assertArrayEquals(new int[]{0, 3}, bfs.search(graph, 0, 3, closedQ).path());

        BitSet blockedEndpoint = new BitSet();
        blockedEndpoint.set(3);
        assertEquals(SearchStatus.ENDPOINT_CLOSED,
                dijkstra.search(graph, 0, 3, new SearchOptions(blockedEndpoint, 300)).status());
        assertEquals(SearchStatus.ENDPOINT_CLOSED,
                bfs.search(graph, 0, 3, new SearchOptions(blockedEndpoint, 300)).status());
        assertEquals(SearchStatus.NO_ROUTE, dijkstra.search(graph, 0, 4, normalPenalty).status());
        assertEquals(SearchStatus.NO_ROUTE, bfs.search(graph, 0, 4, normalPenalty).status());
        assertEquals(SearchStatus.ALREADY_THERE, dijkstra.search(graph, 0, 0, normalPenalty).status());
        assertEquals(SearchStatus.ALREADY_THERE, bfs.search(graph, 0, 0, normalPenalty).status());
    }

    private static Graph graphT1() {
        GraphBuilder builder = nodes(6);
        builder.addEdge(1, 2, EdgeKind.RIDE, 60)
                .addEdge(2, 3, EdgeKind.RIDE, 60)
                .addEdge(3, 4, EdgeKind.RIDE, 60)
                .addEdge(4, 5, EdgeKind.RIDE, 60)
                .addEdge(1, 6, EdgeKind.RIDE, 200)
                .addEdge(6, 5, EdgeKind.RIDE, 200);
        return builder.build();
    }

    private static Graph graphT2() {
        GraphBuilder builder = nodes(5);
        builder.addEdge(1, 2, EdgeKind.RIDE, 100)
                .addEdge(2, 3, EdgeKind.TRANSFER, 120)
                .addEdge(3, 4, EdgeKind.RIDE, 100)
                .addEdge(1, 4, EdgeKind.RIDE, 900);
        return builder.build();
    }

    private static GraphBuilder nodes(int count) {
        GraphBuilder builder = new GraphBuilder();
        for (int i = 0; i < count; i++) builder.addNode(i + 1, 4.6, -74.1);
        return builder;
    }
}
