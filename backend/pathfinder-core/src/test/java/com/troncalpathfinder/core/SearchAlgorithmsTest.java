package com.troncalpathfinder.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SearchAlgorithmsTest {
    private final Bfs bfs = new Bfs();
    private final Dijkstra dijkstra = new Dijkstra();
    private final AStar aStar = new AStar();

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

        int[] estimates = {200, 150, 100, 50, 0, 150};
        SearchResult guided = aStar.search(graph, 0, 4, options, (node, goal) -> estimates[node]);
        assertEquals(240, guided.totalSeconds());
        assertArrayEquals(new int[]{0, 1, 2, 3, 4}, guided.path());
        assertArrayEquals(new int[]{0, 1, 2, 3, 4}, guided.expanded());
    }

    @Test
    void graphT2AppliesTransferPenaltyAndClosures() {
        Graph graph = graphT2();
        SearchOptions normalPenalty = new SearchOptions(new BitSet(), 300);
        SearchResult shortest = dijkstra.search(graph, 0, 3, normalPenalty);
        assertArrayEquals(new int[]{0, 1, 2, 3}, shortest.path());
        assertEquals(620, shortest.totalSeconds());
        assertArrayEquals(new int[]{0, 1, 2, 3},
                aStar.search(graph, 0, 3, normalPenalty, (node, goal) -> 0).path());
        assertEquals(620, aStar.search(graph, 0, 3, normalPenalty, (node, goal) -> 0).totalSeconds());
        assertArrayEquals(new int[]{0, 3}, bfs.search(graph, 0, 3, normalPenalty).path());
        assertEquals(900, bfs.search(graph, 0, 3, normalPenalty).totalSeconds());

        SearchOptions highPenalty = new SearchOptions(new BitSet(), 1000);
        assertArrayEquals(new int[]{0, 3}, dijkstra.search(graph, 0, 3, highPenalty).path());
        assertEquals(900, dijkstra.search(graph, 0, 3, highPenalty).totalSeconds());
        assertArrayEquals(new int[]{0, 3}, aStar.search(graph, 0, 3, highPenalty, (node, goal) -> 0).path());

        BitSet blockedQ = new BitSet();
        blockedQ.set(1);
        SearchOptions closedQ = new SearchOptions(blockedQ, 300);
        assertArrayEquals(new int[]{0, 3}, dijkstra.search(graph, 0, 3, closedQ).path());
        assertArrayEquals(new int[]{0, 3}, bfs.search(graph, 0, 3, closedQ).path());
        assertArrayEquals(new int[]{0, 3}, aStar.search(graph, 0, 3, closedQ, (node, goal) -> 0).path());

        BitSet blockedEndpoint = new BitSet();
        blockedEndpoint.set(3);
        assertEquals(SearchStatus.ENDPOINT_CLOSED,
                dijkstra.search(graph, 0, 3, new SearchOptions(blockedEndpoint, 300)).status());
        assertEquals(SearchStatus.ENDPOINT_CLOSED,
                bfs.search(graph, 0, 3, new SearchOptions(blockedEndpoint, 300)).status());
        assertEquals(SearchStatus.ENDPOINT_CLOSED,
                aStar.search(graph, 0, 3, new SearchOptions(blockedEndpoint, 300), (node, goal) -> 0).status());
        assertEquals(SearchStatus.NO_ROUTE, dijkstra.search(graph, 0, 4, normalPenalty).status());
        assertEquals(SearchStatus.NO_ROUTE, bfs.search(graph, 0, 4, normalPenalty).status());
        assertEquals(SearchStatus.NO_ROUTE,
                aStar.search(graph, 0, 4, normalPenalty, (node, goal) -> 0).status());
        assertEquals(SearchStatus.ALREADY_THERE, dijkstra.search(graph, 0, 0, normalPenalty).status());
        assertEquals(SearchStatus.ALREADY_THERE, bfs.search(graph, 0, 0, normalPenalty).status());
        assertEquals(SearchStatus.ALREADY_THERE,
                aStar.search(graph, 0, 0, normalPenalty, (node, goal) -> 0).status());
    }

    @Test
    void closedStationsAllowRidePassThroughButNotTransfers() {
        GraphBuilder builder = new GraphBuilder();
        for (int id : new int[]{1, 2, 3, 4, 5, 9}) builder.addNode(id, 4.6, -74.1);
        Graph graph = builder.addEdge(1, 2, EdgeKind.RIDE, 100)
                .addEdge(2, 3, EdgeKind.RIDE, 100)
                .addEdge(3, 9, EdgeKind.RIDE, 100)
                .addEdge(9, 5, EdgeKind.RIDE, 400)
                .addEdge(3, 4, EdgeKind.TRANSFER, 60)
                .addEdge(4, 5, EdgeKind.RIDE, 50)
                .build();
        // Node indices follow ascending station ids: 1->0, 2->1, 3->2, 4->3, 5->4, 9->5.
        int[] openPathViaTransfer = {0, 1, 2, 3, 4};
        int[] closedPathViaRide = {0, 1, 2, 5, 4};

        SearchOptions open = new SearchOptions(new BitSet(), 300);
        assertEquals(610, dijkstra.search(graph, 0, 4, open).totalSeconds());
        assertArrayEquals(openPathViaTransfer, dijkstra.search(graph, 0, 4, open).path());

        BitSet blockedStation3 = new BitSet();
        blockedStation3.set(2);
        SearchOptions closed = new SearchOptions(blockedStation3, 300);
        int[] expectedSeconds = {700};

        SearchResult breadthFirst = bfs.search(graph, 0, 4, closed);
        assertEquals(SearchStatus.FOUND, breadthFirst.status());
        assertArrayEquals(closedPathViaRide, breadthFirst.path());
        assertEquals(expectedSeconds[0], breadthFirst.totalSeconds());

        SearchResult shortest = dijkstra.search(graph, 0, 4, closed);
        assertEquals(SearchStatus.FOUND, shortest.status());
        assertArrayEquals(closedPathViaRide, shortest.path());
        assertEquals(expectedSeconds[0], shortest.totalSeconds());

        SearchResult guided = aStar.search(graph, 0, 4, closed, (node, goal) -> 0);
        assertEquals(SearchStatus.FOUND, guided.status());
        assertArrayEquals(closedPathViaRide, guided.path());
        assertEquals(expectedSeconds[0], guided.totalSeconds());
        assertEquals(shortest.totalSeconds(), guided.totalSeconds());
    }

    @Test
    void aStarReopensAnExpandedNodeWhenItsCostImproves() {
        GraphBuilder builder = nodes(4);
        Graph graph = builder.addEdge(1, 2, EdgeKind.RIDE, 5)
                .addEdge(1, 3, EdgeKind.RIDE, 1)
                .addEdge(3, 2, EdgeKind.RIDE, 1)
                .addEdge(2, 4, EdgeKind.RIDE, 50)
                .build();
        int[] estimate = {0, 0, 51, 0};

        SearchResult result = aStar.search(graph, 0, 3, new SearchOptions(new BitSet(), 0),
                (node, goal) -> estimate[node]);

        assertEquals(52, result.totalSeconds());
        assertArrayEquals(new int[]{0, 2, 1, 3}, result.path());
        // The list records each node's first expansion even though node 1 is expanded again.
        assertArrayEquals(new int[]{0, 1, 2, 3}, result.expanded());
    }

    @Test
    void aStarMatchesDijkstraOnTwoHundredSeededGeometricGraphs() {
        Random random = new Random(42);
        SearchOptions options = new SearchOptions(new BitSet(), 0);
        double metersPerSecond = 25.0 / 3.6;

        for (int sample = 0; sample < 200; sample++) {
            int count = 30;
            double[] x = new double[count];
            double[] y = new double[count];
            GraphBuilder builder = new GraphBuilder();
            for (int node = 0; node < count; node++) {
                x[node] = random.nextDouble() * 10_000;
                y[node] = random.nextDouble() * 10_000;
                builder.addNode(node + 1, 4.0 + y[node] / 100_000, -75.0 + x[node] / 100_000);
            }
            // A chain keeps each generated graph connected; random extra links vary its shape.
            for (int node = 0; node < count - 1; node++) {
                addGeometricRide(builder, node, node + 1, x, y, metersPerSecond, random);
            }
            for (int first = 0; first < count; first++) {
                for (int second = first + 2; second < count; second++) {
                    if (random.nextDouble() < 0.08) {
                        addGeometricRide(builder, first, second, x, y, metersPerSecond, random);
                    }
                }
            }
            Graph graph = builder.build();
            int start = random.nextInt(count);
            int goal;
            do goal = random.nextInt(count); while (goal == start);
            Heuristic heuristic = (node, target) -> (int) Math.floor(
                    Math.hypot(x[node] - x[target], y[node] - y[target]) / metersPerSecond);

            SearchResult reference = dijkstra.search(graph, start, goal, options);
            SearchResult guided = aStar.search(graph, start, goal, options, heuristic);
            assertEquals(reference.found(), guided.found(), "reachability in sample " + sample);
            assertEquals(reference.totalSeconds(), guided.totalSeconds(), "cost in sample " + sample);
            assertTrue(guided.expanded().length <= count);
        }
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

    private static void addGeometricRide(GraphBuilder builder, int first, int second,
                                         double[] x, double[] y, double metersPerSecond,
                                         Random random) {
        double distanceMeters = Math.hypot(x[first] - x[second], y[first] - y[second]);
        int minimumSeconds = (int) Math.ceil(distanceMeters / metersPerSecond);
        int seconds = minimumSeconds + random.nextInt(31);
        builder.addEdge(first + 1, second + 1, EdgeKind.RIDE, Math.max(1, seconds));
    }
}
