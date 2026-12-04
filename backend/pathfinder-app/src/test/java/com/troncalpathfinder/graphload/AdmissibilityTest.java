package com.troncalpathfinder.graphload;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.troncalpathfinder.core.Graph;
import com.troncalpathfinder.importer.NetworkDefinition;
import com.troncalpathfinder.importer.NetworkImporter;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;

class AdmissibilityTest {
    @Test
    void haversineEstimateDoesNotExceedAnyBaseEdgeWeightInRealNetwork() throws IOException {
        Path data = findDataDirectory();
        NetworkDefinition definition = new NetworkImporter().importFiles(
                data.resolve("raw/Estaciones_Troncales_de_TRANSMILENIO.csv"),
                data.resolve("raw/Trazados_Troncales_de_TRANSMILENIO.geojson"),
                data.resolve("network_links.csv"));
        Graph graph = new GraphFactory(25, 30).create(definition);
        HaversineHeuristic heuristic = new HaversineHeuristic(graph, 25);
        int checked = 0;

        for (int from = 0; from < graph.nodeCount(); from++) {
            for (int edge = graph.firstEdge(from); edge < graph.edgeLimit(from); edge++) {
                int to = graph.targetAt(edge);
                int estimate = heuristic.estimateSeconds(from, to);
                int weight = graph.baseSecondsAt(edge);
                int fromNode = from;
                int edgeIndex = edge;
                assertTrue(weight >= estimate,
                        () -> "Edge " + graph.idAt(fromNode) + "-" + graph.idAt(to)
                                + " has weight " + weight + " below heuristic " + estimate
                                + " (" + graph.kindAt(edgeIndex) + ")");
                checked++;
            }
        }

        assertTrue(checked > 0, "The imported graph should contain edges");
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
