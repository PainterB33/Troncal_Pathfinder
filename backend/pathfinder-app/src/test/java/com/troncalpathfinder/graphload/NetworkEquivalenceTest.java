package com.troncalpathfinder.graphload;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.troncalpathfinder.core.AStar;
import com.troncalpathfinder.core.Bfs;
import com.troncalpathfinder.core.Dijkstra;
import com.troncalpathfinder.core.Graph;
import com.troncalpathfinder.core.SearchOptions;
import com.troncalpathfinder.core.SearchResult;
import com.troncalpathfinder.importer.NetworkDefinition;
import com.troncalpathfinder.importer.NetworkImporter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.Random;
import org.junit.jupiter.api.Test;

class NetworkEquivalenceTest {
    private static final long SEED = 42L;
    private static final int QUERY_COUNT = 1_000;

    private final Bfs bfs = new Bfs();
    private final Dijkstra dijkstra = new Dijkstra();
    private final AStar aStar = new AStar();

    @Test
    void algorithmsAgreeOnReachabilityAndOptimalCostForOneThousandNetworkQueries() throws IOException {
        Path data = findDataDirectory();
        NetworkDefinition definition = new NetworkImporter().importFiles(
                data.resolve("raw/Estaciones_Troncales_de_TRANSMILENIO.csv"),
                data.resolve("raw/Trazados_Troncales_de_TRANSMILENIO.geojson"),
                data.resolve("network_links.csv"));
        Graph graph = new GraphFactory(25, 30).create(definition);
        HaversineHeuristic heuristic = new HaversineHeuristic(graph, 25);
        Random random = new Random(SEED);

        for (int query = 0; query < QUERY_COUNT; query++) {
            int start = random.nextInt(graph.nodeCount());
            int goal;
            do goal = random.nextInt(graph.nodeCount()); while (goal == start);
            BitSet blocked = randomBlockedNodes(random, graph.nodeCount());
            int transferPenaltySeconds = random.nextInt(901);
            SearchOptions options = new SearchOptions(blocked, transferPenaltySeconds);

            SearchResult shortest = dijkstra.search(graph, start, goal, options);
            SearchResult guided = aStar.search(graph, start, goal, options, heuristic);
            SearchResult breadthFirst = bfs.search(graph, start, goal, options);

            assertEquals(shortest.found(), guided.found(),
                    "Dijkstra/A* reachability mismatch in query " + query);
            assertEquals(shortest.found(), breadthFirst.found(),
                    "Dijkstra/BFS reachability mismatch in query " + query);
            if (shortest.found()) {
                assertEquals(shortest.totalSeconds(), guided.totalSeconds(),
                        "Dijkstra/A* cost mismatch in query " + query);
            }
        }
    }

    private static BitSet randomBlockedNodes(Random random, int nodeCount) {
        BitSet blocked = new BitSet(nodeCount);
        int count = random.nextInt(6);
        while (blocked.cardinality() < count) blocked.set(random.nextInt(nodeCount));
        return blocked;
    }

    private static Path findDataDirectory() throws IOException {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path candidate = current.resolve("data");
            if (Files.isRegularFile(candidate.resolve("raw/Estaciones_Troncales_de_TRANSMILENIO.csv"))) {
                return candidate;
            }
            current = current.getParent();
        }
        throw new IOException("Could not find repository data/raw directory from the test working directory");
    }
}
